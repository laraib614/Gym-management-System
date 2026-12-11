package gym;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import gym.api.AuthHandler;
import gym.api.DashboardHandler;
import gym.api.MembersHandler;
import gym.api.PlansHandler;
import gym.api.ProductsHandler;
import gym.api.PurchasesHandler;
import gym.api.TrainersHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.Executors;

/**
 * Embedded Java HTTP Server for the Gym Management System.
 * Serves both:
 *  - Static frontend assets from ./frontend
 *  - REST JSON API endpoints under /api/* (backed by local MySQL via JDBC)
 */
public final class Server {

    public static void main(String[] args) throws IOException {
        int port = 8000;
        if (args.length > 0) {
            try { port = Integer.parseInt(args[0]); } catch (NumberFormatException ignored) {}
        }

        Path frontendDir = Paths.get("frontend").toAbsolutePath().normalize();
        if (!Files.isDirectory(frontendDir)) {
            System.err.println("[ERROR] Could not find 'frontend' directory at: " + frontendDir);
            System.exit(1);
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(Executors.newCachedThreadPool());

        // ── API Router (/api/*) ──────────────────────────────────────────────
        server.createContext("/api/", exchange -> {
            try {
                routeApi(exchange);
            } catch (Exception e) {
                e.printStackTrace();
                try {
                    HttpUtil.sendError(exchange, 500, "Internal server error: " + e.getMessage());
                } catch (IOException ignored) {}
            }
        });

        // ── Static Frontend File Server (/*) ─────────────────────────────────
        server.createContext("/", exchange -> {
            try {
                serveStaticFile(exchange, frontendDir);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        server.start();
        System.out.println("==============================================================");
        System.out.println("  Gym Management System — Java Localhost Server Running");
        System.out.println("  Database   : MySQL (" + DatabaseConfig.DB_HOST + ":" + DatabaseConfig.DB_PORT + "/" + DatabaseConfig.DB_NAME + ")");
        System.out.println("  DB User    : " + DatabaseConfig.DB_USER + "  (configured via .env)");
        System.out.println("  Landing URL: http://localhost:" + port + "/landing.html");
        System.out.println("  Login URL  : http://localhost:" + port + "/login.html");
        System.out.println("  Dashboard  : http://localhost:" + port + "/index.html");
        System.out.println("==============================================================");
    }

    private static void routeApi(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (path.endsWith("/") && path.length() > 1) {
            path = path.substring(0, path.length() - 1);
        }

        switch (path) {
            case "/api/auth"          -> AuthHandler.handleLogin(exchange);
            case "/api/check_session" -> AuthHandler.handleCheckSession(exchange);
            case "/api/logout"        -> AuthHandler.handleLogout(exchange);
            case "/api/dashboard"     -> DashboardHandler.handle(exchange);
            case "/api/members"       -> MembersHandler.handle(exchange);
            case "/api/trainers"      -> TrainersHandler.handle(exchange);
            case "/api/plans"         -> PlansHandler.handle(exchange);
            case "/api/products"      -> ProductsHandler.handle(exchange);
            case "/api/purchases"     -> PurchasesHandler.handle(exchange);
            default                   -> HttpUtil.sendError(exchange, 404, "API endpoint not found: " + path);
        }
    }

    private static void serveStaticFile(HttpExchange exchange, Path frontendRoot) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod()) &&
            !"HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            exchange.close();
            return;
        }

        String rawPath = exchange.getRequestURI().getPath();
        if (rawPath == null || rawPath.isEmpty() || "/".equals(rawPath)) {
            rawPath = "/landing.html";
        }

        String relative = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        Path target = frontendRoot.resolve(relative).normalize();

        // Prevent directory traversal outside frontend/
        if (!target.startsWith(frontendRoot) || !Files.isRegularFile(target)) {
            byte[] notFound = "404 Not Found".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
            exchange.sendResponseHeaders(404, notFound.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(notFound);
            }
            return;
        }

        byte[] content = Files.readAllBytes(target);
        exchange.getResponseHeaders().set("Content-Type", contentTypeFor(target.getFileName().toString()));
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        } else {
            exchange.sendResponseHeaders(200, content.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(content);
            }
        }
    }

    private static String contentTypeFor(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "text/html; charset=UTF-8";
        if (lower.endsWith(".css"))  return "text/css; charset=UTF-8";
        if (lower.endsWith(".js"))   return "application/javascript; charset=UTF-8";
        if (lower.endsWith(".json")) return "application/json; charset=UTF-8";
        if (lower.endsWith(".svg"))  return "image/svg+xml";
        if (lower.endsWith(".png"))  return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".ico"))  return "image/x-icon";
        return "application/octet-stream";
    }
}
