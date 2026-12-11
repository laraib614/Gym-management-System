-- ============================================================
--  GYM MANAGEMENT SYSTEM — MySQL Database Schema & Queries
--  Run in MySQL Workbench or MySQL Command Line:
--      mysql -u laraib -p < database/gym_management.sql
--      (or: mysql -u root -p < database/gym_management.sql)
-- ============================================================

CREATE DATABASE IF NOT EXISTS gym_management;
USE gym_management;

-- 1. Admin table (for Admin Login)
CREATE TABLE IF NOT EXISTS Admin (
    admin_id INT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL
);

-- 2. Membership Plan table
CREATE TABLE IF NOT EXISTS Membership_Plan (
    membership_id INT PRIMARY KEY AUTO_INCREMENT,
    plan_name VARCHAR(50),
    duration_months INT,
    price DECIMAL(10,2)
);

-- 3. Trainer table
CREATE TABLE IF NOT EXISTS Trainer (
    trainer_id INT PRIMARY KEY AUTO_INCREMENT,
    trainer_name VARCHAR(100),
    specialization VARCHAR(100),
    phone VARCHAR(15),
    salary DECIMAL(10,2)
);

-- 4. Product table
CREATE TABLE IF NOT EXISTS Product (
    product_id INT PRIMARY KEY AUTO_INCREMENT,
    product_name VARCHAR(100),
    category VARCHAR(50),
    price DECIMAL(10,2),
    stock_quantity INT
);

-- 5. Member table
CREATE TABLE IF NOT EXISTS Member (
    member_id INT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100),
    age INT,
    gender VARCHAR(10),
    phone VARCHAR(15),
    join_date DATE,
    membership_id INT,
    trainer_id INT,

    FOREIGN KEY (membership_id)
    REFERENCES Membership_Plan(membership_id),

    FOREIGN KEY (trainer_id)
    REFERENCES Trainer(trainer_id)
);

-- 6. Purchase table
CREATE TABLE IF NOT EXISTS Purchase (
    purchase_id INT PRIMARY KEY AUTO_INCREMENT,
    member_id INT,
    product_id INT,
    quantity INT,
    total_price DECIMAL(10,2),
    purchase_date DATE,

    FOREIGN KEY (member_id)
    REFERENCES Member(member_id),

    FOREIGN KEY (product_id)
    REFERENCES Product(product_id)
);

-- ============================================================
--  SEED DATA (safe to run on a fresh database)
-- ============================================================

INSERT IGNORE INTO Admin (admin_id, username, password)
VALUES (1, 'admin', '$2y$10$HiVp7ipsGnQNK0OfXQd3Au.HOhl45X0zEb.D5tQKCiO0g1tjkyCuy');

INSERT IGNORE INTO Membership_Plan (membership_id, plan_name, duration_months, price)
VALUES
(1, 'Monthly', 1, 1000.00),
(2, 'Quarterly', 3, 2500.00),
(3, 'Yearly', 12, 9000.00);

INSERT IGNORE INTO Trainer (trainer_id, trainer_name, specialization, phone, salary)
VALUES
(1, 'Rahul', 'Weight Training', '9876543210', 30000.00),
(2, 'Laraib', 'Cardio Training', '9876543211', 28000.00),
(3, 'Nadeem', 'Yoga', '9876543212', 25000.00);

INSERT IGNORE INTO Product (product_id, product_name, category, price, stock_quantity)
VALUES
(1, 'Whey Protein', 'Supplement', 2500.00, 10),
(2, 'Creatine', 'Supplement', 1500.00, 15),
(3, 'Peanut Butter', 'Nutrition', 350.00, 20),
(4, 'Mass Gainer', 'Supplement', 3000.00, 8),
(5, 'Shaker Bottle', 'Accessory', 250.00, 25);

INSERT IGNORE INTO Member (member_id, name, age, gender, phone, join_date, membership_id, trainer_id)
VALUES
(1, 'Arjun', 22, 'Male', '9991110001', '2025-09-01', 1, 1),
(2, 'Manan', 21, 'Male', '9991110002', '2025-09-02', 2, 2),
(3, 'Rohan', 24, 'Male', '9991110003', '2025-09-03', 3, 1),
(4, 'Rishav', 23, 'Male', '9991110004', '2025-09-04', 1, 3);

INSERT IGNORE INTO Purchase (purchase_id, member_id, product_id, quantity, total_price, purchase_date)
VALUES
(1, 1, 1, 1, 2500.00, '2025-09-05'),
(2, 2, 3, 2, 700.00, '2025-09-05'),
(3, 3, 2, 1, 1500.00, '2025-09-06'),
(4, 4, 5, 1, 250.00, '2025-09-06');

-- ============================================================
--  SAMPLE DBMS QUERIES (Run anytime in MySQL Workbench / CLI)
-- ============================================================

-- VIEW ALL MEMBERS
SELECT * FROM Member;

-- VIEW ALL TRAINERS
SELECT * FROM Trainer;

-- VIEW ALL PRODUCTS
SELECT * FROM Product;

-- VIEW ALL MEMBERSHIP PLANS
SELECT * FROM Membership_Plan;

-- VIEW ALL PURCHASES
SELECT * FROM Purchase;

-- SHOW MEMBERS WITH THEIR MEMBERSHIP PLANS
SELECT 
    m.name,
    mp.plan_name,
    mp.price
FROM Member m
JOIN Membership_Plan mp
ON m.membership_id = mp.membership_id;

-- SHOW MEMBERS WITH THEIR TRAINERS
SELECT
    m.name AS member_name,
    t.trainer_name,
    t.specialization
FROM Member m
JOIN Trainer t
ON m.trainer_id = t.trainer_id;

-- SHOW PRODUCT PURCHASES BY MEMBERS
SELECT
    m.name,
    p.product_name,
    pu.quantity,
    pu.total_price
FROM Purchase pu
JOIN Member m
ON pu.member_id = m.member_id
JOIN Product p
ON pu.product_id = p.product_id;

-- TOTAL REVENUE FROM PURCHASES
SELECT SUM(total_price) AS total_revenue
FROM Purchase;

-- COUNT TOTAL MEMBERS
SELECT COUNT(*) AS total_members
FROM Member;

-- PRODUCTS WITH LOW STOCK
SELECT *
FROM Product
WHERE stock_quantity < 10;

-- HIGHEST PRODUCT PRICE
SELECT MAX(price) AS highest_price
FROM Product;

-- MEMBERS WHO PURCHASED PRODUCTS ABOVE 1000
SELECT
    m.name,
    p.product_name,
    pu.total_price
FROM Purchase pu
JOIN Member m
ON pu.member_id = m.member_id
JOIN Product p
ON pu.product_id = p.product_id
WHERE pu.total_price > 1000;

-- SORT PRODUCTS BY PRICE (HIGH TO LOW)
SELECT *
FROM Product
ORDER BY price DESC;

-- COUNT PRODUCTS BY CATEGORY
SELECT
    category,
    COUNT(*) AS total_products
FROM Product
GROUP BY category;

-- SHOW MEMBERS JOINED AFTER A SPECIFIC DATE
SELECT *
FROM Member
WHERE join_date > '2025-09-02';

-- AVERAGE PRODUCT PRICE
SELECT AVG(price) AS average_price
FROM Product;

-- SHOW TRAINERS WITH SALARY ABOVE 25000
SELECT *
FROM Trainer
WHERE salary > 25000;
