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
 * Replaces /api/trainers.php — Trainer CRUD operations on MySQL Trainer table.
 */
public final class TrainersHandler {

    private TrainersHandler() {}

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
        String sql = """
            SELECT
                t.*,
                COUNT(m.member_id) AS member_count
            FROM Trainer t
            LEFT JOIN Member m ON t.trainer_id = m.trainer_id
            GROUP BY t.trainer_id
            ORDER BY t.trainer_id
            """;

        List<Map<String, Object>> trainers = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("trainer_id", rs.getInt("trainer_id"));
                row.put("trainer_name", rs.getString("trainer_name"));
                row.put("specialization", rs.getString("specialization"));
                row.put("phone", rs.getString("phone"));
                row.put("salary", rs.getBigDecimal("salary"));
                row.put("member_count", rs.getInt("member_count"));
                trainers.add(row);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("data", trainers);
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handlePost(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        String name  = JsonUtil.getString(body, "trainer_name");
        String spec  = JsonUtil.getString(body, "specialization");
        String phone = JsonUtil.getString(body, "phone");
        double sal   = JsonUtil.getDouble(body, "salary", 0);

        if (!phone.matches("^[0-9]{10}$")) {
            HttpUtil.sendError(exchange, 400, "Phone number must be exactly 10 digits.");
            return;
        }
        if (name.isEmpty() || spec.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "trainer_name and specialization are required.");
            return;
        }

        String sql = "INSERT INTO Trainer (trainer_name, specialization, phone, salary) VALUES (?, ?, ?, ?)";
        int insertId = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, spec);
            ps.setString(3, phone);
            ps.setDouble(4, sal);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) insertId = keys.getInt(1);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("id", insertId);
        res.put("message", "Trainer '" + name + "' added.");
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handlePut(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int id       = JsonUtil.getInt(body, "trainer_id", 0);
        String name  = JsonUtil.getString(body, "trainer_name");
        String spec  = JsonUtil.getString(body, "specialization");
        String phone = JsonUtil.getString(body, "phone");
        double sal   = JsonUtil.getDouble(body, "salary", 0);

        if (!phone.matches("^[0-9]{10}$")) {
            HttpUtil.sendError(exchange, 400, "Phone number must be exactly 10 digits.");
            return;
        }
        if (id == 0 || name.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "trainer_id and trainer_name are required.");
            return;
        }

        String sql = "UPDATE Trainer SET trainer_name=?, specialization=?, phone=?, salary=? WHERE trainer_id=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, spec);
            ps.setString(3, phone);
            ps.setDouble(4, sal);
            ps.setInt(5, id);
            ps.executeUpdate();
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Trainer updated.");
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handleDelete(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int id = JsonUtil.getInt(body, "trainer_id", 0);
        if (id == 0) {
            String qp = HttpUtil.getQueryParam(exchange, "trainer_id");
            if (qp != null) {
                try { id = Integer.parseInt(qp); } catch (NumberFormatException ignored) {}
            }
        }

        if (id == 0) {
            HttpUtil.sendError(exchange, 400, "trainer_id is required.");
            return;
        }

        try (PreparedStatement check = conn.prepareStatement("SELECT COUNT(*) AS c FROM Member WHERE trainer_id=?")) {
            check.setInt(1, id);
            try (ResultSet rs = check.executeQuery()) {
                int count = rs.next() ? rs.getInt("c") : 0;
                if (count > 0) {
                    HttpUtil.sendError(exchange, 409, "Cannot delete: " + count + " member(s) assigned to this trainer.");
                    return;
                }
            }
        }

        try (PreparedStatement del = conn.prepareStatement("DELETE FROM Trainer WHERE trainer_id=?")) {
            del.setInt(1, id);
            del.executeUpdate();
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Trainer deleted.");
        HttpUtil.sendJson(exchange, 200, res);
    }
}
