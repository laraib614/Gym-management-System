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
 * Replaces /api/plans.php — Membership_Plan CRUD operations on MySQL.
 */
public final class PlansHandler {

    private PlansHandler() {}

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
                mp.*,
                COUNT(m.member_id) AS enrolled_members
            FROM Membership_Plan mp
            LEFT JOIN Member m ON mp.membership_id = m.membership_id
            GROUP BY mp.membership_id
            ORDER BY mp.membership_id
            """;

        List<Map<String, Object>> plans = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("membership_id", rs.getInt("membership_id"));
                row.put("plan_name", rs.getString("plan_name"));
                row.put("duration_months", rs.getInt("duration_months"));
                row.put("price", rs.getBigDecimal("price"));
                row.put("enrolled_members", rs.getInt("enrolled_members"));
                plans.add(row);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("data", plans);
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handlePost(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        String name  = JsonUtil.getString(body, "plan_name");
        int duration = JsonUtil.getInt(body, "duration_months", 0);
        double price = JsonUtil.getDouble(body, "price", 0);

        if (name.isEmpty() || duration == 0 || price == 0) {
            HttpUtil.sendError(exchange, 400, "plan_name, duration_months, and price are required.");
            return;
        }

        String sql = "INSERT INTO Membership_Plan (plan_name, duration_months, price) VALUES (?, ?, ?)";
        int insertId = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setInt(2, duration);
            ps.setDouble(3, price);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) insertId = keys.getInt(1);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("id", insertId);
        res.put("message", "Plan '" + name + "' created.");
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handlePut(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int id       = JsonUtil.getInt(body, "membership_id", 0);
        String name  = JsonUtil.getString(body, "plan_name");
        int duration = JsonUtil.getInt(body, "duration_months", 0);
        double price = JsonUtil.getDouble(body, "price", 0);

        if (id == 0 || name.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "membership_id and plan_name are required.");
            return;
        }

        String sql = "UPDATE Membership_Plan SET plan_name=?, duration_months=?, price=? WHERE membership_id=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setInt(2, duration);
            ps.setDouble(3, price);
            ps.setInt(4, id);
            ps.executeUpdate();
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Plan updated.");
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handleDelete(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int id = JsonUtil.getInt(body, "membership_id", 0);
        if (id == 0) {
            String qp = HttpUtil.getQueryParam(exchange, "membership_id");
            if (qp != null) {
                try { id = Integer.parseInt(qp); } catch (NumberFormatException ignored) {}
            }
        }

        if (id == 0) {
            HttpUtil.sendError(exchange, 400, "membership_id is required.");
            return;
        }

        try (PreparedStatement check = conn.prepareStatement("SELECT COUNT(*) AS c FROM Member WHERE membership_id=?")) {
            check.setInt(1, id);
            try (ResultSet rs = check.executeQuery()) {
                int count = rs.next() ? rs.getInt("c") : 0;
                if (count > 0) {
                    HttpUtil.sendError(exchange, 409, "Cannot delete: " + count + " member(s) are on this plan.");
                    return;
                }
            }
        }

        try (PreparedStatement del = conn.prepareStatement("DELETE FROM Membership_Plan WHERE membership_id=?")) {
            del.setInt(1, id);
            del.executeUpdate();
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Plan deleted.");
        HttpUtil.sendJson(exchange, 200, res);
    }
}
