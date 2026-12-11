# System Design — Gym Management System

## 1. High-Level Architecture

The application uses a clean three-tier local architecture running entirely on `localhost` without external application servers (no XAMPP, Apache, or Tomcat required):

```mermaid
flowchart LR
    subgraph Client["Browser (http://localhost:8000)"]
        UI["HTML5 / CSS3 Pages\n(landing, login, index, pages/*)"]
        JS["Vanilla JS Client\n(frontend/js/app.js)"]
        UI --> JS
    end

    subgraph JavaBackend["Java Localhost Server (gym.Server :8000)"]
        Static["Static File Handler\n(serves ./frontend/*)"]
        Router["REST API Router\n(/api/*)"]
        Handlers["JDBC API Handlers\n(Auth, Dashboard, Members,\nTrainers, Plans, Products, Purchases)"]
        Config["DatabaseConfig.java\n(Loads gitignored .env)"]
        Router --> Handlers
        Handlers --> Config
    end

    subgraph Database["Local PC MySQL Server 8.0 (:3306)"]
        MySQL[("gym_management\nRelational DB")]
    end

    Tools["MySQL Workbench /\nMySQL Command Line"]

    UI -- "GET *.html, *.css, *.js" --> Static
    JS -- "fetch JSON (GET/POST/PUT/DELETE)" --> Router
    Config -- "JDBC (mysql-connector-j)" --> MySQL
    Tools -- "SQL Queries (-u laraib / root)" --> MySQL
```

---

## 2. Database Schema & ER Diagram

All tables reside in the `gym_management` schema using `InnoDB` and `utf8mb4` encoding.

```mermaid
erDiagram
    ADMIN {
        int admin_id PK
        varchar username UK
        varchar password
    }

    MEMBERSHIP_PLAN {
        int membership_id PK
        varchar plan_name
        int duration_months
        decimal price
    }

    TRAINER {
        int trainer_id PK
        varchar trainer_name
        varchar specialization
        varchar phone
        decimal salary
    }

    MEMBER {
        int member_id PK
        varchar name
        int age
        varchar gender
        varchar phone
        date join_date
        int membership_id FK
        int trainer_id FK
    }

    PRODUCT {
        int product_id PK
        varchar product_name
        varchar category
        decimal price
        int stock_quantity
    }

    PURCHASE {
        int purchase_id PK
        int member_id FK
        int product_id FK
        int quantity
        decimal total_price
        date purchase_date
    }

    MEMBERSHIP_PLAN ||--o{ MEMBER : "enrolls"
    TRAINER ||--o{ MEMBER : "trains"
    MEMBER ||--o{ PURCHASE : "makes"
    PRODUCT ||--o{ PURCHASE : "included_in"
```

### Normalization Summary (3NF)
- **1NF:** Every attribute stores atomic scalar values; primary keys uniquely identify all rows.
- **2NF:** All non-key columns depend on the whole single-column primary key of their respective table (`Purchase` separates line-item events from `Member` and `Product`).
- **3NF:** Plan pricing/duration live solely in `Membership_Plan`; trainer specialization/salary live solely in `Trainer`; product unit price/category live solely in `Product`. (`Purchase.total_price` snapshots transaction value at purchase time.)

---

## 3. Java Backend Design (`backend/`)

### Package Layout
```text
backend/
├── lib/
│   ├── mysql-connector-j-9.7.0.jar         # Official MySQL JDBC Type-4 Driver
│   └── spring-security-crypto-7.1.1.jar    # Standalone BCrypt verifier ($2a$/$2b$/$2y$)
└── src/gym/
    ├── Server.java                         # Embedded HttpServer, static file server & /api/* router
    ├── DatabaseConfig.java                 # Loads MySQL settings from gitignored .env / env vars & creates JDBC connections
    ├── HttpUtil.java                       # CORS headers, cookie extraction, query params & JSON responses
    ├── JsonUtil.java                       # Zero-dependency JSON parser & serializer
    ├── SessionManager.java                 # ConcurrentHashMap session store (GYMSESSID cookie)
    └── api/
        ├── AuthHandler.java                # Login, session check, and logout
        ├── DashboardHandler.java           # Aggregate analytics, joins, low-stock & recent activity
        ├── MembersHandler.java             # Member CRUD + transactional purchase cascade delete
        ├── TrainersHandler.java            # Trainer CRUD + assigned-member FK delete guard
        ├── PlansHandler.java               # Membership_Plan CRUD + enrolled-member FK delete guard
        ├── ProductsHandler.java            # Product CRUD + linked-purchase FK delete guard
        └── PurchasesHandler.java           # Purchase create/delete + transactional stock deduction/restore
```

### PHP-to-Java Conversion Mapping

| Legacy PHP File | Java Replacement | Key Improvements |
| :--- | :--- | :--- |
| `frontend/api/config.php` | `gym.DatabaseConfig` + `gym.HttpUtil` | Centralized `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD`, `DB_NAME` constants with JDBC connection handling. |
| `frontend/api/auth.php` | `gym.api.AuthHandler::handleLogin` | Parameterized `PreparedStatement` + `BCrypt.checkpw()` compatible with existing `$2y$10$...` hashes. |
| `frontend/api/check_session.php` | `gym.api.AuthHandler::handleCheckSession` | Thread-safe in-memory session lookup via `HttpOnly` `GYMSESSID` cookie. |
| `frontend/api/logout.php` | `gym.api.AuthHandler::handleLogout` | Invalidates session token, clears cookie, and sends `302` redirect to `/login.html`. |
| `frontend/api/dashboard.php` | `gym.api.DashboardHandler` | Executes all dashboard aggregate, `LEFT JOIN`, and `GROUP BY` queries over a single pooled/reused JDBC connection per request. |
| `frontend/api/members.php` | `gym.api.MembersHandler` | Parameterized SQL + atomic transaction when deleting a member and their purchases. |
| `frontend/api/trainers.php` | `gym.api.TrainersHandler` | Parameterized SQL + `409 Conflict` guard when members reference the trainer. |
| `frontend/api/plans.php` | `gym.api.PlansHandler` | Parameterized SQL + `409 Conflict` guard when members reference the plan. |
| `frontend/api/products.php` | `gym.api.ProductsHandler` | Parameterized SQL + `409 Conflict` guard when purchases reference the product. |
| `frontend/api/purchases.php` | `gym.api.PurchasesHandler` | Row-locked (`FOR UPDATE`) transactional stock check, purchase insert, and stock deduction/restoration. |

---

## 4. REST API Contract

All endpoints accept and return `application/json; charset=UTF-8` (except `/api/logout`, which performs an HTTP `302` redirect).

| Endpoint | Methods | Description | Status Codes |
| :--- | :--- | :--- | :--- |
| `/api/auth` | `POST` | Authenticate `{ username, password }` and set `GYMSESSID` cookie | `200`, `400`, `401`, `405`, `500` |
| `/api/check_session` | `GET` | Verify active admin session cookie | `200`, `401` |
| `/api/logout` | `GET`, `POST` | Destroy session and redirect to `../login.html` | `302` |
| `/api/dashboard` | `GET` | Return KPI stats, recent members/purchases, plan distribution & low-stock items | `200`, `405`, `500` |
| `/api/members` | `GET`, `POST`, `PUT`, `DELETE` | List members (with plan & trainer joins), create, update, or delete member | `200`, `400`, `405`, `500` |
| `/api/trainers` | `GET`, `POST`, `PUT`, `DELETE` | List trainers (with assigned member counts), create, update, or delete trainer | `200`, `400`, `405`, `409`, `500` |
| `/api/plans` | `GET`, `POST`, `PUT`, `DELETE` | List plans (with enrollment counts), create, update, or delete plan | `200`, `400`, `405`, `409`, `500` |
| `/api/products` | `GET`, `POST`, `PUT`, `DELETE` | List products, create, update, or delete product | `200`, `400`, `405`, `409`, `500` |
| `/api/purchases` | `GET`, `POST`, `DELETE` | List purchases + revenue summary, record purchase (deduct stock), or delete (restore stock) | `200`, `400`, `404`, `405`, `409`, `500` |

---

## 5. Frontend Design (`frontend/`)

- **Visual System (`frontend/css/style.css`):** Dark obsidian surface palette (`--bg-dark: #0a0b0e`, `--bg-card: #13151a`, `--bg-elevated: #1a1d24`) paired with high-contrast amber gold accents (`--accent: #f5a623`) and `Barlow Condensed` / `Barlow` typography.
- **API Client (`frontend/js/app.js`):**
  - Resolves `API_BASE` dynamically relative to `app.js` (`new URL('../api', document.currentScript.src)`), enabling identical behavior from both root pages (`frontend/index.html`) and nested views (`frontend/pages/*.html`) on any localhost port.
  - Provides reusable `apiGet`, `apiPost`, `apiPut`, `apiDelete`, `fmt.currency` (`en-IN` ₹ formatting), `fmt.date`, modal controllers, toast notifications, and client-side live table search.
