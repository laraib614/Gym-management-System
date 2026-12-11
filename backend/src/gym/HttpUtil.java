package gym;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HTTP request/response utilities shared across all API handlers.
 */
public final class HttpUtil {

    private HttpUtil() {}

    /**
     * Applies CORS headers (including credentials support) and handles OPTIONS preflight.
     * Returns true if the request was an OPTIONS preflight and has already been answered.
     */
    public static boolean handleCorsAndPreflight(HttpExchange exchange) throws IOException {
        Headers reqHeaders = exchange.getRequestHeaders();
        Headers resHeaders = exchange.getResponseHeaders();

        String origin = reqHeaders.getFirst("Origin");
        if (origin != null && !origin.isBlank()) {
            resHeaders.set("Access-Control-Allow-Origin", origin);
            resHeaders.set("Access-Control-Allow-Credentials", "true");
        } else {
            resHeaders.set("Access-Control-Allow-Origin", "*");
        }
        resHeaders.set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        resHeaders.set("Access-Control-Allow-Headers", "Content-Type");

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
            return true;
        }
        return false;
    }

    /**
     * Sends a JSON response with the given HTTP status code.
     */
    public static void sendJson(HttpExchange exchange, int statusCode, Map<String, Object> payload) throws IOException {
        byte[] bytes = JsonUtil.stringify(payload).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    /**
     * Sends an error JSON response: {"success": false, "error": message}
     */
    public static void sendError(HttpExchange exchange, int statusCode, String errorMessage) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("error", errorMessage);
        sendJson(exchange, statusCode, body);
    }

    /**
     * Sends a database error JSON response matching the original config.php behavior.
     */
    public static void sendDbError(HttpExchange exchange, Exception e) throws IOException {
        sendError(exchange, 500, "Database connection failed: " + e.getMessage());
    }

    /**
     * Reads and parses the JSON request body into a Map.
     */
    public static Map<String, Object> readJsonBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            return JsonUtil.parseObject(raw);
        }
    }

    /**
     * Extracts a query parameter from the request URI, or returns null if absent.
     */
    public static String getQueryParam(HttpExchange exchange, String paramName) {
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null || query.isEmpty()) return null;
        for (String pair : query.split("&")) {
            int idx = pair.indexOf('=');
            String k = idx >= 0 ? pair.substring(0, idx) : pair;
            String v = idx >= 0 ? pair.substring(idx + 1) : "";
            if (paramName.equals(URLDecoder.decode(k, StandardCharsets.UTF_8))) {
                return URLDecoder.decode(v, StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    /**
     * Reads a specific cookie value from the Cookie request header.
     */
    public static String getCookie(HttpExchange exchange, String cookieName) {
        List<String> cookies = exchange.getRequestHeaders().get("Cookie");
        if (cookies == null) return null;
        for (String header : cookies) {
            for (String part : header.split(";")) {
                String trimmed = part.trim();
                int eq = trimmed.indexOf('=');
                if (eq > 0) {
                    String name = trimmed.substring(0, eq).trim();
                    String val  = trimmed.substring(eq + 1).trim();
                    if (cookieName.equals(name)) {
                        return val;
                    }
                }
            }
        }
        return null;
    }
}
