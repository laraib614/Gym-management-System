# Gym Management System (Fitness Freak)

A full-stack relational **DBMS mini-project** built to manage gym operations — member enrollment, trainer assignments, membership plans, supplement/equipment inventory, purchase tracking, and live revenue analytics.

Runs directly on **`localhost`** using a lightweight **Java + JDBC** backend connected straight to your PC's local **MySQL Server 8.0** — **no XAMPP, Apache, or PHP required**.

---

## Tech Stack

- **Frontend:** HTML5, CSS3, Vanilla JavaScript (`fetch` REST client)
- **Backend:** Java (JDK 17+ / JDK 25), `com.sun.net.httpserver.HttpServer`, JDBC (`PreparedStatement`), BCrypt authentication
- **Database:** MySQL Server 8.0 (`127.0.0.1:3306`, schema: `gym_management`)
- **Documentation:** See [`context.md`](context.md) for domain rules & background, and [`design.md`](design.md) for ER diagrams, architecture & REST API specifications.

---

## Project Architecture

```text
Gym-management-System/
├── start.bat                       # One-click compile & run on http://localhost:8000
├── .env                            # <-- LOCAL MYSQL CREDENTIALS (gitignored, never pushed to GitHub)
├── .env.example                    # Safe environment template for GitHub
├── context.md                      # Domain context, business rules & migration notes
├── design.md                       # System architecture, ER diagram & API specification
├── README.md                       # Setup, MySQL configuration & usage guide
├── database/
│   └── gym_management.sql          # Full MySQL schema, seed data & sample DBMS queries
├── backend/
│   ├── lib/
│   │   ├── mysql-connector-j-9.7.0.jar
│   │   └── spring-security-crypto-7.1.1.jar
│   └── src/gym/
│       ├── DatabaseConfig.java     # Loads DB settings from .env / environment variables
│       ├── Server.java             # Embedded HTTP server (static files + /api/* router)
│       ├── HttpUtil.java           # HTTP, CORS, cookie & JSON response helpers
│       ├── JsonUtil.java           # Lightweight JSON parser & serializer
│       ├── SessionManager.java     # In-memory HTTP session manager (GYMSESSID)
│       └── api/
│           ├── AuthHandler.java        # /api/auth, /api/check_session, /api/logout
│           ├── DashboardHandler.java   # /api/dashboard
│           ├── MembersHandler.java     # /api/members
│           ├── TrainersHandler.java    # /api/trainers
│           ├── PlansHandler.java       # /api/plans
│           ├── ProductsHandler.java    # /api/products
│           └── PurchasesHandler.java   # /api/purchases
└── frontend/
    ├── landing.html                # Public gym landing page
    ├── login.html                  # Admin login page
    ├── index.html                  # Live admin dashboard
    ├── css/style.css               # Application stylesheet
    ├── js/app.js                   # Shared REST API client & UI helpers
    └── pages/
        ├── members.html            # Member CRUD UI
        ├── trainers.html           # Trainer CRUD UI
        ├── plans.html              # Membership Plan CRUD UI
        ├── products.html           # Product inventory CRUD UI
        └── purchases.html          # Purchase recording & revenue UI
```

---

## 1. Where to Edit Your MySQL Username & Password

Your real MySQL credentials live in **`.env`** in the project root. Because `.env` is listed in `.gitignore`, your real database password is **never** uploaded to GitHub.

Open **`.env`** (or copy `.env.example` to `.env` after cloning) and set your PC's MySQL username and password:

```dotenv
DB_HOST=127.0.0.1
DB_PORT=3306
DB_USER=root
DB_PASSWORD=laraib614
DB_NAME=gym_management
```

*(Because `DatabaseConfig.java` reads `.env` at runtime, changes to `.env` take effect as soon as you start/restart `start.bat` — no code edits needed.)*

---

## 2. Database Setup & Running Queries (MySQL Workbench / CLI)

Your PC's `MySQL80` service runs on port **`3306`** and shares the exact same `gym_management` database with the Java backend:

### Option A — MySQL Workbench
1. Open **MySQL Workbench** and connect to your local MySQL instance (`127.0.0.1:3306`) using your username (`laraib` or `root`) and password.
2. Open `database/gym_management.sql` to create tables/seed data (if running on a fresh machine) or execute any of the included DBMS queries (`SELECT`, `JOIN`, `GROUP BY`, `SUM`, `AVG`, `MAX`).

### Option B — MySQL Command Line
```powershell
# Connect interactively using your MySQL username:
& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u laraib -p -P 3306 gym_management

# Or import the full SQL schema & seed script on a fresh setup:
cmd /c '"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p -P 3306 < database\gym_management.sql'
```

Any `INSERT`, `UPDATE`, or `DELETE` query you run in MySQL Workbench or the MySQL CLI immediately reflects on the web dashboard, and any changes made in the web UI are immediately visible in your SQL queries.

---

## 3. How to Run on Localhost

### Quick Start (One Click)
Double-click **`start.bat`** (or run `.\start.bat` in PowerShell / Command Prompt from the project root).

It compiles the Java backend into `backend/out/` and launches the localhost server on port `8000`:
- **Landing Page:** http://localhost:8000/landing.html (or http://localhost:8000/)
- **Admin Login:** http://localhost:8000/login.html
- **Dashboard:** http://localhost:8000/index.html

### Manual Compile & Run (Terminal)
```powershell
mkdir backend\out -Force
javac -encoding UTF-8 -cp "backend\lib\*" -d "backend\out" backend\src\gym\*.java backend\src\gym\api\*.java
java -cp "backend\out;backend\lib\*" gym.Server 8000
```

---

## Features Summary

- **Dashboard Analytics:** Live member/trainer/plan/product counts, total purchase revenue, membership plan distribution chart, recent activity tables, and low-stock (`< 10`) alerts.
- **Member Management:** Add, edit, search, and delete members with plan & trainer `LEFT JOIN` views and 10-digit phone validation.
- **Trainer Management:** Manage specializations, salaries, and live assigned-member counts with foreign-key deletion protection.
- **Membership Plans:** Manage plan durations, pricing, per-month breakdown, and enrolled member counts.
- **Product & Purchase Tracking:** Filter inventory by category, record member purchases with automatic stock validation/deduction, and restore stock automatically when a purchase is deleted.
