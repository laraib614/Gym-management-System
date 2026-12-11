# Project Context — Gym Management System (Fitness Freak)

## 1. Overview & Purpose

**Gym Management System (Fitness Freak)** is a full-stack relational **Database Management System (DBMS)** project designed to manage day-to-day fitness center operations on `localhost`. It pairs a responsive dark-themed web interface with a pure **Java JDBC REST backend** connected directly to the local PC's **MySQL Server 8.0** database (`gym_management`).

The system demonstrates core DBMS principles in an operational application:
- Relational schema design and **Third Normal Form (3NF)** normalization
- Primary Key (`PK`) and Foreign Key (`FK`) referential integrity
- Parameterized SQL CRUD operations via Java **JDBC (`PreparedStatement`)**
- Multi-table `JOIN` queries, `GROUP BY` aggregations, and SQL summary functions (`COUNT`, `SUM`, `AVG`, `MAX`)
- Atomic database transactions (`COMMIT` / `ROLLBACK`) for multi-step mutations such as inventory deduction and cascading member cleanup

---

## 2. Actors & User Flows

| Actor | Entry Point | Capabilities |
| :--- | :--- | :--- |
| **Visitor** | `landing.html` | Browse gym overview, mission, facilities, feature highlights, and navigate to Admin Login. |
| **Gym Admin** | `login.html` → `index.html` | Authenticate against the `Admin` table (BCrypt hash), view live analytics on the Dashboard, and perform full CRUD across Members, Trainers, Membership Plans, Products, and Purchases. |
| **Database User / Developer** | MySQL Workbench / MySQL CLI | Connect directly to `127.0.0.1:3306` (`gym_management`) using their MySQL username (e.g. `laraib` or `root`) to run ad-hoc SQL queries that reflect live in the web dashboard. |

---

## 3. Domain Entities & Business Rules

1. **Admin (`Admin`)**
   - Single-administrator authentication model storing `username` (unique) and BCrypt-hashed `password`.
   - Login establishes an `HttpOnly` cookie session (`GYMSESSID`).

2. **Membership Plans (`Membership_Plan`)**
   - Defines plan tiers (e.g., *Monthly*, *Quarterly*, *Yearly*) with `duration_months` and `price` (₹).
   - **Deletion Guard:** A plan cannot be deleted while one or more members are enrolled in it (`HTTP 409 Conflict`).

3. **Trainers (`Trainer`)**
   - Tracks `trainer_name`, `specialization`, 10-digit `phone`, and monthly `salary`.
   - **Validation:** Phone numbers must match `^[0-9]{10}$`.
   - **Deletion Guard:** A trainer cannot be deleted while assigned to any active member (`HTTP 409 Conflict`).

4. **Members (`Member`)**
   - Tracks `name`, `age` (10–99), `gender`, 10-digit `phone`, `join_date`, required `membership_id` (`FK → Membership_Plan`), and optional `trainer_id` (`FK → Trainer`, nullable).
   - **Transactional Delete:** Deleting a member deletes their linked `Purchase` records first within a single JDBC transaction before removing the `Member` row.

5. **Products (`Product`)**
   - Store catalog covering *Supplement*, *Nutrition*, *Accessory*, and *Equipment* categories with unit `price` and `stock_quantity`.
   - **Low-Stock Alert:** Products with `stock_quantity < 10` are surfaced automatically in the Dashboard's Low Stock Alert banner.
   - **Deletion Guard:** A product cannot be deleted if historical purchase records reference it (`HTTP 409 Conflict`).

6. **Purchases (`Purchase`)**
   - Links a `Member` and a `Product` with `quantity`, computed `total_price` (`unit_price × quantity`), and `purchase_date`.
   - **Inventory Consistency:**
     - Creating a purchase locks the product row (`SELECT ... FOR UPDATE`), verifies `quantity <= stock_quantity`, inserts the purchase, and decrements `stock_quantity` in one transaction.
     - Deleting a purchase restores `stock_quantity` and deletes the purchase row in one transaction.

---

## 4. Technical Context & XAMPP-to-Java Migration

- **Previous Setup (Legacy):** Required XAMPP Control Panel (Apache on port `8080`, project copied inside `C:\xampp\htdocs\`, procedural PHP scripts in `frontend/api/*.php`, and XAMPP's separate MariaDB instance on port `3307`).
- **Current Setup:**
  - **Zero XAMPP / Zero PHP Dependency:** An embedded Java HTTP server (`gym.Server`, built on JDK's `com.sun.net.httpserver.HttpServer`) serves both the static `frontend/` pages and the `/api/*` JSON endpoints on `http://localhost:8000`.
  - **Direct Local MySQL Connection:** Connects straight to the PC's native **MySQL Server 8.0** (`127.0.0.1:3306`) via MySQL Connector/J (`JDBC`), sharing the exact same database instance used by **MySQL Workbench** and **MySQL Command Line**.
  - **GitHub-Safe Secret Management:** Database host, port, username, and password are stored locally in a gitignored `.env` file (with `.env.example` tracked as a safe template) and read dynamically at startup by `backend/src/gym/DatabaseConfig.java`.
