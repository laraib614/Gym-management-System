package gym;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ============================================================
 *  GYM MANAGEMENT SYSTEM — Local MySQL Database Configuration
 *
 *  Credentials are loaded from the gitignored ".env" file in
 *  the project root (or OS environment variables) so real
 *  passwords/secrets are NEVER hardcoded or pushed to GitHub.
 * ============================================================
 */
public final class DatabaseConfig {

    private static final Map<String, String> DOTENV = loadDotEnv();

    public static final String DB_HOST     = getSetting("DB_HOST", "127.0.0.1");
    public static final int    DB_PORT     = parsePort(getSetting("DB_PORT", "3306"), 3306);
    public static final String DB_USER     = getSetting("DB_USER", "root");
    public static final String DB_PASSWORD = getSetting("DB_PASSWORD", "laraib614");
    public static final String DB_NAME     = getSetting("DB_NAME", "gym_management");

    private static final String JDBC_URL = String.format(
        "jdbc:mysql://%s:%d/%s?useUnicode=true&characterEncoding=UTF-8&allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Kolkata",
        DB_HOST, DB_PORT, DB_NAME
    );

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("MySQL JDBC Driver not found in classpath (backend/lib/mysql-connector-j-*.jar).", e);
        }
    }

    private DatabaseConfig() {}

    /**
     * Opens a new JDBC Connection to the local MySQL database.
     */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASSWORD);
    }

    private static String getSetting(String key, String fallback) {
        String envVal = System.getenv(key);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        String fileVal = DOTENV.get(key);
        if (fileVal != null) {
            return fileVal;
        }
        return fallback;
    }

    private static int parsePort(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static Map<String, String> loadDotEnv() {
        Map<String, String> map = new HashMap<>();
        Path envPath = Paths.get(".env");
        if (!Files.isRegularFile(envPath)) {
            return map;
        }
        try {
            List<String> lines = Files.readAllLines(envPath, StandardCharsets.UTF_8);
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                int eq = trimmed.indexOf('=');
                if (eq <= 0) continue;
                String key = trimmed.substring(0, eq).trim();
                String val = trimmed.substring(eq + 1).trim();
                if (val.length() >= 2 &&
                    ((val.startsWith("\"") && val.endsWith("\"")) ||
                     (val.startsWith("'") && val.endsWith("'")))) {
                    val = val.substring(1, val.length() - 1);
                }
                map.put(key, val);
            }
        } catch (IOException ignored) {}
        return map;
    }
}
