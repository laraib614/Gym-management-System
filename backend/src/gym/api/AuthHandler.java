package gym.api;

import com.sun.net.httpserver.HttpExchange;
import gym.DatabaseConfig;
import gym.HttpUtil;
import gym.JsonUtil;
import gym.SessionManager;
import org.springframework.security.crypto.bcrypt.BCrypt;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Replaces /api/auth.php, /api/check_session.php, and /api/logout.php.
 */
public final class AuthHandler {

    private AuthHandler() {}

    /**
     * POST /api/auth — Admin login using MySQL Admin table + BCrypt verification.
     */
    public static void handleLogin(HttpExchange exchange) throws IOException {
        if (HttpUtil.handleCorsAndPreflight(exchange)) return;

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpUtil.sendError(exchange, 405, "Method not allowed.");
            return;
        }

        Map<String, Object> body = HttpUtil.readJsonBody(exchange);
        String username = JsonUtil.getString(body, "username");
        String password = JsonUtil.getString(body, "password");

        if (username.isEmpty() || password.isEmpty()) {
            HttpUtil.sendError(exchange, 400, "Username and password are required.");
            return;
        }

        String sql = "SELECT admin_id, username, password FROM Admin WHERE username = ? LIMIT 1";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    HttpUtil.sendError(exchange, 401, "Invalid username or password.");
                    return;
                }

                int adminId       = rs.getInt("admin_id");
                String dbUsername = rs.getString("username");
                String dbHash     = rs.getString("password");

                boolean matches = false;
                if (dbHash != null && !dbHash.isEmpty()) {
                    try {
                        matches = BCrypt.checkpw(password, dbHash);
                    } catch (IllegalArgumentException ignored) {
                        matches = false;
                    }
                }

                if (!matches) {
                    HttpUtil.sendError(exchange, 401, "Invalid username or password.");
                    return;
                }

                String token = SessionManager.createSession(adminId, dbUsername);
                exchange.getResponseHeaders().add(
                    "Set-Cookie",
                    SessionManager.COOKIE_NAME + "=" + token + "; Path=/; HttpOnly; SameSite=Lax"
                );

                Map<String, Object> res = new LinkedHashMap<>();
                res.put("success", true);
                res.put("message", "Login successful.");
                res.put("username", dbUsername);
                HttpUtil.sendJson(exchange, 200, res);
            }
        } catch (SQLException e) {
            HttpUtil.sendDbError(exchange, e);
        }
    }

    /**
     * GET /api/check_session — Validates active admin session cookie.
     */
    public static void handleCheckSession(HttpExchange exchange) throws IOException {
        if (HttpUtil.handleCorsAndPreflight(exchange)) return;

        String token = HttpUtil.getCookie(exchange, SessionManager.COOKIE_NAME);
        SessionManager.AdminSession session = SessionManager.getSession(token);

        if (session != null) {
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("success", true);
            res.put("username", session.username());
            HttpUtil.sendJson(exchange, 200, res);
        } else {
            HttpUtil.sendError(exchange, 401, "Not authenticated.");
        }
    }

    /**
     * GET/POST /api/logout — Destroys admin session and redirects to ../login.html.
     */
    public static void handleLogout(HttpExchange exchange) throws IOException {
        if (HttpUtil.handleCorsAndPreflight(exchange)) return;

        String token = HttpUtil.getCookie(exchange, SessionManager.COOKIE_NAME);
        SessionManager.destroySession(token);

        exchange.getResponseHeaders().add(
            "Set-Cookie",
            SessionManager.COOKIE_NAME + "=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax"
        );
        exchange.getResponseHeaders().set("Location", "/login.html");
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }
}
