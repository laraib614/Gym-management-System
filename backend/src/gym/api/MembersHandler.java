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
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Replaces /api/members.php — Member CRUD operations on MySQL Member table.
 */
public final class MembersHandler {

    private MembersHandler() {}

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
                m.member_id,
                m.name,
                m.age,
                m.gender,
                m.phone,
                m.join_date,
                m.membership_id,
                m.trainer_id,
                mp.plan_name,
                mp.price AS plan_price,
                t.trainer_name,
                t.specialization
            FROM Member m
            LEFT JOIN Membership_Plan mp ON m.membership_id = mp.membership_id
            LEFT JOIN Trainer t          ON m.trainer_id    = t.trainer_id
            ORDER BY m.member_id
            """;

        List<Map<String, Object>> members = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("member_id", rs.getInt("member_id"));
                row.put("name", rs.getString("name"));
                row.put("age", rs.getInt("age"));
                row.put("gender", rs.getString("gender"));
                row.put("phone", rs.getString("phone"));
                row.put("join_date", rs.getString("join_date"));
                int planId = rs.getInt("membership_id");
                row.put("membership_id", rs.wasNull() ? null : planId);
                int trnId = rs.getInt("trainer_id");
                row.put("trainer_id", rs.wasNull() ? null : trnId);
                row.put("plan_name", rs.getString("plan_name"));
                row.put("plan_price", rs.getBigDecimal("plan_price"));
                row.put("trainer_name", rs.getString("trainer_name"));
                row.put("specialization", rs.getString("specialization"));
                members.add(row);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("data", members);
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handlePost(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        String name   = JsonUtil.getString(body, "name");
        int age       = JsonUtil.getInt(body, "age", 0);
        String gender = JsonUtil.getString(body, "gender");
        String phone  = JsonUtil.getString(body, "phone");
        String date   = JsonUtil.getString(body, "join_date");
        if (date.isEmpty()) date = LocalDate.now().toString();
        int planId    = JsonUtil.getInt(body, "membership_id", 0);
        int trnId     = JsonUtil.getInt(body, "trainer_id", 0);

        if (!phone.matches("^[0-9]{10}$")) {
            HttpUtil.sendError(exchange, 400, "Phone number must be exactly 10 digits.");
            return;
        }
        if (name.isEmpty() || age == 0 || gender.isEmpty() || planId == 0) {
            HttpUtil.sendError(exchange, 400, "name, age, gender, and membership_id are required.");
            return;
        }

        String sql = """
            INSERT INTO Member (name, age, gender, phone, join_date, membership_id, trainer_id)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """;
        int insertId = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setInt(2, age);
            ps.setString(3, gender);
            ps.setString(4, phone);
            ps.setString(5, date);
            ps.setInt(6, planId);
            if (trnId > 0) {
                ps.setInt(7, trnId);
            } else {
                ps.setNull(7, Types.INTEGER);
            }
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) insertId = keys.getInt(1);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("id", insertId);
        res.put("message", "Member '" + name + "' added.");
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handlePut(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int id        = JsonUtil.getInt(body, "member_id", 0);
        String name   = JsonUtil.getString(body, "name");
        int age       = JsonUtil.getInt(body, "age", 0);
        String gender = JsonUtil.getString(body, "gender");
        String phone  = JsonUtil.getString(body, "phone");
        String date   = JsonUtil.getString(body, "join_date");
        int planId    = JsonUtil.getInt(body, "membership_id", 0);
        int trnId     = JsonUtil.getInt(body, "trainer_id", 0);

        if (!phone.matches("^[0-9]{10}$")) {
            HttpUtil.sendError(exchange, 400, "Phone number must be exactly 10 digits.");
            return;
        }
        if (id == 0 || name.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "member_id and name are required.");
            return;
        }

        String sql = """
            UPDATE Member
            SET name=?, age=?, gender=?, phone=?, join_date=?, membership_id=?, trainer_id=?
            WHERE member_id=?
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setInt(2, age);
            ps.setString(3, gender);
            ps.setString(4, phone);
            ps.setString(5, date);
            ps.setInt(6, planId);
            if (trnId > 0) {
                ps.setInt(7, trnId);
            } else {
                ps.setNull(7, Types.INTEGER);
            }
            ps.setInt(8, id);
            ps.executeUpdate();
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Member updated.");
        HttpUtil.sendJson(exchange, 200, res);
    }

    private static void handleDelete(HttpExchange exchange, Connection conn) throws SQLException, IOException {
        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        int id = JsonUtil.getInt(body, "member_id", 0);
        if (id == 0) {
            String qp = HttpUtil.getQueryParam(exchange, "member_id");
            if (qp != null) {
                try { id = Integer.parseInt(qp); } catch (NumberFormatException ignored) {}
            }
        }

        if (id == 0) {
            HttpUtil.sendError(exchange, 400, "member_id is required.");
            return;
        }

        boolean prevAuto = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement ps1 = conn.prepareStatement("DELETE FROM Purchase WHERE member_id=?")) {
                ps1.setInt(1, id);
                ps1.executeUpdate();
            }
            try (PreparedStatement ps2 = conn.prepareStatement("DELETE FROM Member WHERE member_id=?")) {
                ps2.setInt(1, id);
                ps2.executeUpdate();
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
        res.put("message", "Member and their purchases deleted.");
        HttpUtil.sendJson(exchange, 200, res);
    }
}
