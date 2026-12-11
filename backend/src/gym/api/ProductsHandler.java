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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Replaces /api/products.php — Product CRUD operations on MySQL Product table.
 */
public final class ProductsHandler {

    private ProductsHandler() {}

    public static void handle(HttpExchange exchange) throws IOException {
        if (HttpUtil.handleCorsAndPreflight(exchange)) return;

        String method = exchange.getRequestMethod().toUpperCase();

        try (Connection conn = DatabaseConfig.getConnection()) {
            switch (method) {
                case "GET" -> handleGet(exchange, conn);
                case "POST" -> handlePost(exchange, conn);
                case "PUT" -> handlePut(exchange, conn);
                case "DELETE" -> handleDelete(exchange, conn);
                default -> HttpUtil.sendError(exchange, 405, "Method not allowed.");
            }
        } catch (SQLException e) {
            HttpUtil.sendDbError(exchange, e);
        }
    }

    private static void handleGet(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        List<Map<String, Object>> products = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM Product ORDER BY product_id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("product_id", rs.getInt("product_id"));
                row.put("product_name", rs.getString("product_name"));
                row.put("category", rs.getString("category"));
                row.put("price", rs.getBigDecimal("price"));
                row.put("stock_quantity", rs.getInt("stock_quantity"));
                products.add(row);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("data", products);
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handlePost(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        String name  = JsonUtil.getString(body, "product_name");
        String cat   = JsonUtil.getString(body, "category");
        double price = JsonUtil.getDouble(body, "price", 0);
        int stock    = JsonUtil.getInt(body, "stock_quantity", 0);

        if (name.isEmpty() || cat.isEmpty() || price == 0) {
            HttpUtil.sendError(exchange, 400, "product_name, category, and price are required.");
            return;
        }

        String sql = "INSERT INTO Product (product_name, category, price, stock_quantity) VALUES (?, ?, ?, ?)";
        int insertId = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, cat);
            ps.setDouble(3, price);
            ps.setInt(4, stock);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) insertId = keys.getInt(1);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("id", insertId);
        res.put("message", "Product '" + name + "' added.");
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handlePut(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int id       = JsonUtil.getInt(body, "product_id", 0);
        String name  = JsonUtil.getString(body, "product_name");
        String cat   = JsonUtil.getString(body, "category");
        double price = JsonUtil.getDouble(body, "price", 0);
        int stock    = JsonUtil.getInt(body, "stock_quantity", 0);

        if (id == 0 || name.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "product_id and product_name are required.");
            return;
        }

        String sql = "UPDATE Product SET product_name=?, category=?, price=?, stock_quantity=? WHERE product_id=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, cat);
            ps.setDouble(3, price);
            ps.setInt(4, stock);
            ps.setInt(5, id);
            ps.executeUpdate();
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Product updated.");
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handleDelete(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int id = JsonUtil.getInt(body, "product_id", 0);
        if (id == 0) {
            String qp = HttpUtil.getQueryParam(exchange, "product_id");
            if (qp != null) {
                try { id = Integer.parseInt(qp); } catch (NumberFormatException ignored) {}
            }
        }

        if (id == 0) {
            HttpUtil.sendError(exchange, 400, "product_id is required.");
            return;
        }

        try (PreparedStatement check = conn.prepareStatement("SELECT COUNT(*) AS c FROM Purchase WHERE product_id=?")) {
            check.setInt(1, id);
            try (ResultSet rs = check.executeQuery()) {
                int count = rs.next() ? rs.getInt("c") : 0;
                if (count > 0) {
                    HttpUtil.sendError(exchange, 409, "Cannot delete: " + count + " purchase record(s) linked to this product.");
                    return;
                }
            }
        }

        try (PreparedStatement del = conn.prepareStatement("DELETE FROM Product WHERE product_id=?")) {
            del.setInt(1, id);
            del.executeUpdate();
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Product deleted.");
        HttpUtil.sendJson(exchange, 200, res);
    }
}
