package gym.api;

import com.sun.net.httpserver.HttpExchange;
import gym.DatabaseConfig;
import gym.HttpUtil;
import gym.JsonUtil;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Replaces /api/purchases.php — Purchase CRUD & inventory stock management.
 */
public final class PurchasesHandler {

    private PurchasesHandler() {}

    public static void handle(HttpExchange exchange) throws IOException {
        if (HttpUtil.handleCorsAndPreflight(exchange)) return;

        String method = exchange.getRequestMethod().toUpperCase();

        try (Connection conn = DatabaseConfig.getConnection()) {
            switch (method) {
                case "GET" -> handleGet(exchange, conn);
                case "POST" -> handlePost(exchange, conn);
                case "DELETE" -> handleDelete(exchange, conn);
                default -> HttpUtil.sendError(exchange, 405, "Method not allowed.");
            }
        } catch (SQLException e) {
            HttpUtil.sendDbError(exchange, e);
        }
    }

    private static void handleGet(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        String sql = """
            SELECT
                pu.purchase_id,
                pu.member_id,
                pu.product_id,
                pu.quantity,
                pu.total_price,
                pu.purchase_date,
                m.name  AS member_name,
                p.product_name,
                p.category,
                p.price AS unit_price
            FROM Purchase pu
            JOIN Member  m ON pu.member_id  = m.member_id
            JOIN Product p ON pu.product_id = p.product_id
            ORDER BY pu.purchase_id DESC
            """;

        List<Map<String, Object>> purchases = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("purchase_id", rs.getInt("purchase_id"));
                row.put("member_id", rs.getInt("member_id"));
                row.put("product_id", rs.getInt("product_id"));
                row.put("quantity", rs.getInt("quantity"));
                row.put("total_price", rs.getBigDecimal("total_price"));
                row.put("purchase_date", rs.getString("purchase_date"));
                row.put("member_name", rs.getString("member_name"));
                row.put("product_name", rs.getString("product_name"));
                row.put("category", rs.getString("category"));
                row.put("unit_price", rs.getBigDecimal("unit_price"));
                purchases.add(row);
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COALESCE(SUM(total_price), 0) AS total_revenue, COUNT(*) AS total_purchases FROM Purchase");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                summary.put("total_revenue", rs.getBigDecimal("total_revenue"));
                summary.put("total_purchases", rs.getInt("total_purchases"));
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("data", purchases);
        res.put("summary", summary);
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handlePost(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int memberId  = JsonUtil.getInt(body, "member_id", 0);
        int productId = JsonUtil.getInt(body, "product_id", 0);
        int qty       = JsonUtil.getInt(body, "quantity", 0);
        String date   = JsonUtil.getString(body, "purchase_date");
        if (date.isEmpty()) date = LocalDate.now().toString();

        if (memberId == 0 || productId == 0 || qty <= 0) {
            HttpUtil.sendError(exchange, 400, "member_id, product_id, and quantity are required.");
            return;
        }

        boolean prevAuto = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            double unitPrice;
            int stock;
            String productName;

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT price, stock_quantity, product_name FROM Product WHERE product_id=? FOR UPDATE")) {
                ps.setInt(1, productId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        conn.rollback();
                        HttpUtil.sendError(exchange, 404, "Product not found.");
                        return;
                    }
                    unitPrice   = rs.getDouble("price");
                    stock       = rs.getInt("stock_quantity");
                    productName = rs.getString("product_name");
                }
            }

            if (qty > stock) {
                conn.rollback();
                HttpUtil.sendError(exchange, 409, "Only " + stock + " unit(s) in stock for '" + productName + "'.");
                return;
            }

            double totalPrice = unitPrice * qty;
            int purchaseId = 0;

            String insSql = """
                INSERT INTO Purchase (member_id, product_id, quantity, total_price, purchase_date)
                VALUES (?, ?, ?, ?, ?)
                """;
            try (PreparedStatement ins = conn.prepareStatement(insSql, Statement.RETURN_GENERATED_KEYS)) {
                ins.setInt(1, memberId);
                ins.setInt(2, productId);
                ins.setInt(3, qty);
                ins.setDouble(4, totalPrice);
                ins.setString(5, date);
                ins.executeUpdate();
                try (ResultSet keys = ins.getGeneratedKeys()) {
                    if (keys.next()) purchaseId = keys.getInt(1);
                }
            }

            try (PreparedStatement upd = conn.prepareStatement(
                    "UPDATE Product SET stock_quantity = stock_quantity - ? WHERE product_id = ?")) {
                upd.setInt(1, qty);
                upd.setInt(2, productId);
                upd.executeUpdate();
            }

            conn.commit();

            String displayPrice = (totalPrice == Math.rint(totalPrice))
                ? String.valueOf((long) totalPrice)
                : String.format("%.2f", totalPrice);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("success", true);
            res.put("id", purchaseId);
            res.put("total_price", totalPrice);
            res.put("message", "Purchase recorded. Total: \u20B9" + displayPrice);
            HttpUtil.sendJson(exchange, 200, res);
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(prevAuto);
        }
    }

    private static void handleDelete(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int id = JsonUtil.getInt(body, "purchase_id", 0);
        if (id == 0) {
            String qp = HttpUtil.getQueryParam(exchange, "purchase_id");
            if (qp != null) {
                try { id = Integer.parseInt(qp); } catch (NumberFormatException ignored) {}
            }
        }

        if (id == 0) {
            HttpUtil.sendError(exchange, 400, "purchase_id is required.");
            return;
        }

        boolean prevAuto = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement sel = conn.prepareStatement(
                    "SELECT product_id, quantity FROM Purchase WHERE purchase_id=?")) {
                sel.setInt(1, id);
                try (ResultSet rs = sel.executeQuery()) {
                    if (rs.next()) {
                        int prodId = rs.getInt("product_id");
                        int qty    = rs.getInt("quantity");
                        try (PreparedStatement upd = conn.prepareStatement(
                                "UPDATE Product SET stock_quantity = stock_quantity + ? WHERE product_id = ?")) {
                            upd.setInt(1, qty);
                            upd.setInt(2, prodId);
                            upd.executeUpdate();
                        }
                    }
                }
            }

            try (PreparedStatement del = conn.prepareStatement("DELETE FROM Purchase WHERE purchase_id=?")) {
                del.setInt(1, id);
                del.executeUpdate();
            }

            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(prevAuto);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Purchase deleted and stock restored.");
        HttpUtil.sendJson(exchange, 200, res);
    }
}
