package gym.api;

import com.sun.net.httpserver.HttpExchange;
import gym.DatabaseConfig;
import gym.HttpUtil;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Replaces /api/dashboard.php — Live gym analytics from MySQL.
 */
public final class DashboardHandler {

    private DashboardHandler() {}

    public static void handle(HttpExchange exchange) throws IOException {
        if (HttpUtil.handleCorsAndPreflight(exchange)) return;

        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpUtil.sendError(exchange, 405, "Method not allowed.");
            return;
        }

        try (Connection conn = DatabaseConfig.getConnection()) {
            int totalMembers   = queryInt(conn, "SELECT COUNT(*) FROM Member");
            int totalTrainers  = queryInt(conn, "SELECT COUNT(*) FROM Trainer");
            int totalPlans     = queryInt(conn, "SELECT COUNT(*) FROM Membership_Plan");
            int totalProducts  = queryInt(conn, "SELECT COUNT(*) FROM Product");
            int totalPurchases = queryInt(conn, "SELECT COUNT(*) FROM Purchase");

            double totalRevenue = queryDouble(conn, "SELECT COALESCE(SUM(total_price), 0) FROM Purchase");
            double highestPrice = queryDouble(conn, "SELECT COALESCE(MAX(price), 0) FROM Product");
            double avgPrice     = Math.round(queryDouble(conn, "SELECT COALESCE(AVG(price), 0) FROM Product") * 100.0) / 100.0;

            // Low stock products (< 10)
            List<Map<String, Object>> lowStock = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM Product WHERE stock_quantity < 10");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("product_id", rs.getInt("product_id"));
                    row.put("product_name", rs.getString("product_name"));
                    row.put("category", rs.getString("category"));
                    row.put("price", rs.getBigDecimal("price"));
                    row.put("stock_quantity", rs.getInt("stock_quantity"));
                    lowStock.add(row);
                }
            }

            // Plan distribution (members per plan)
            List<Map<String, Object>> planDistribution = new ArrayList<>();
            String planSql = """
                SELECT mp.plan_name, COUNT(m.member_id) AS member_count
                FROM Membership_Plan mp
                LEFT JOIN Member m ON mp.membership_id = m.membership_id
                GROUP BY mp.membership_id
                ORDER BY mp.membership_id
                """;
            try (PreparedStatement ps = conn.prepareStatement(planSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("plan_name", rs.getString("plan_name"));
                    row.put("member_count", rs.getInt("member_count"));
                    planDistribution.add(row);
                }
            }

            // Recent members (last 5)
            List<Map<String, Object>> recentMembers = new ArrayList<>();
            String recentMembersSql = """
                SELECT m.name, mp.plan_name, m.join_date
                FROM Member m
                LEFT JOIN Membership_Plan mp ON m.membership_id = mp.membership_id
                ORDER BY m.member_id DESC
                LIMIT 5
                """;
            try (PreparedStatement ps = conn.prepareStatement(recentMembersSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("name", rs.getString("name"));
                    row.put("plan_name", rs.getString("plan_name"));
                    row.put("join_date", rs.getString("join_date"));
                    recentMembers.add(row);
                }
            }

            // Recent purchases (last 5)
            List<Map<String, Object>> recentPurchases = new ArrayList<>();
            String recentPurchasesSql = """
                SELECT m.name AS member_name, p.product_name, pu.total_price, pu.purchase_date
                FROM Purchase pu
                JOIN Member  m ON pu.member_id  = m.member_id
                JOIN Product p ON pu.product_id = p.product_id
                ORDER BY pu.purchase_id DESC
                LIMIT 5
                """;
            try (PreparedStatement ps = conn.prepareStatement(recentPurchasesSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("member_name", rs.getString("member_name"));
                    row.put("product_name", rs.getString("product_name"));
                    row.put("total_price", rs.getBigDecimal("total_price"));
                    row.put("purchase_date", rs.getString("purchase_date"));
                    recentPurchases.add(row);
                }
            }

            // Products by category
            List<Map<String, Object>> categoryBreakdown = new ArrayList<>();
            String catSql = """
                SELECT category, COUNT(*) AS total_products
                FROM Product
                GROUP BY category
                """;
            try (PreparedStatement ps = conn.prepareStatement(catSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("category", rs.getString("category"));
                    row.put("total_products", rs.getInt("total_products"));
                    categoryBreakdown.add(row);
                }
            }

            // Trainers with salary > 25000
            List<Map<String, Object>> highSalaryTrainers = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM Trainer WHERE salary > 25000");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("trainer_id", rs.getInt("trainer_id"));
                    row.put("trainer_name", rs.getString("trainer_name"));
                    row.put("specialization", rs.getString("specialization"));
                    row.put("phone", rs.getString("phone"));
                    row.put("salary", rs.getBigDecimal("salary"));
                    highSalaryTrainers.add(row);
                }
            }

            Map<String, Object> stats = new LinkedHashMap<>();
            stats.put("total_members", totalMembers);
            stats.put("total_trainers", totalTrainers);
            stats.put("total_plans", totalPlans);
            stats.put("total_products", totalProducts);
            stats.put("total_purchases", totalPurchases);
            stats.put("total_revenue", totalRevenue);
            stats.put("highest_price", highestPrice);
            stats.put("avg_price", avgPrice);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("success", true);
            res.put("stats", stats);
            res.put("low_stock", lowStock);
            res.put("plan_distribution", planDistribution);
            res.put("recent_members", recentMembers);
            res.put("recent_purchases", recentPurchases);
            res.put("category_breakdown", categoryBreakdown);
            res.put("high_salary_trainers", highSalaryTrainers);

            HttpUtil.sendJson(exchange, 200, res);
        } catch (SQLException e) {
            HttpUtil.sendDbError(exchange, e);
        }
    }

    private static int queryInt(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static double queryDouble(Connection conn, String sql) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getDouble(1) : 0.0;
        }
    }
}
