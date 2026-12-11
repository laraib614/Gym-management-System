package gym;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory HTTP session store replacing PHP $_SESSION.
 */
public final class SessionManager {

    public static final String COOKIE_NAME = "GYMSESSID";

    public record AdminSession(int adminId, String username, long createdAt) {}

    private static final Map<String, AdminSession> SESSIONS = new ConcurrentHashMap<>();
    private static final SecureRandom RANDOM = new SecureRandom();

    private SessionManager() {}

    public static String createSession(int adminId, String username) {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        SESSIONS.put(token, new AdminSession(adminId, username, System.currentTimeMillis()));
        return token;
    }

    public static AdminSession getSession(String token) {
        if (token == null || token.isBlank()) return null;
        return SESSIONS.get(token);
    }

    public static void destroySession(String token) {
        if (token != null) {
            SESSIONS.remove(token);
        }
    }
}
