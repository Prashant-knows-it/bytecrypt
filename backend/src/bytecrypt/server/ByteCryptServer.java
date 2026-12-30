package bytecrypt.server;

import bytecrypt.api.Ability;
import bytecrypt.engine.GameEngine;
import bytecrypt.engine.JsonUtil;
import bytecrypt.engine.StageDefinitions;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class ByteCryptServer {
    private static final Map<String, GameEngine> SESSIONS = new ConcurrentHashMap<>();
    private static final Deque<String> SESSION_ORDER = new ConcurrentLinkedDeque<>();
    private static final int MAX_SESSIONS = 24;

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        Path staticDir = Paths.get(System.getenv().getOrDefault("STATIC_DIR", "frontend/dist")).toAbsolutePath().normalize();

        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.setExecutor(Executors.newFixedThreadPool(8));

        server.createContext("/api/health", ex -> handle(ex, () ->
            sendJson(ex, 200, "{\"status\":\"ok\",\"javaVersion\":" + JsonUtil.escape(System.getProperty("java.version")) + "}")
        ));

        server.createContext("/api/stages", ex -> handle(ex, () -> {
            StringBuilder sb = new StringBuilder();
            sb.append("{\"stages\":").append(StageDefinitions.toJsonList());
            sb.append(",\"abilities\":[");
            Ability[] all = Ability.values();
            for (int i = 0; i < all.length; i++) {
                Ability a = all[i];
                if (i > 0) sb.append(',');
                sb.append("{\"id\":").append(JsonUtil.escape(a.name()))
                  .append(",\"name\":").append(JsonUtil.escape(a.displayName))
                  .append(",\"requiredLevel\":").append(a.requiredLevel)
                  .append(",\"energyCost\":").append(a.energyCost)
                  .append(",\"cooldownTicks\":").append(a.cooldownTicks)
                  .append(",\"description\":").append(JsonUtil.escape(a.description)).append('}');
            }
            sb.append("]}");
            sendJson(ex, 200, sb.toString());
        }));

        server.createContext("/api/presets", ex -> handle(ex, () ->
            sendJson(ex, 200, CodePresets.toJson())
        ));

        server.createContext("/api/stage-preview", ex -> handle(ex, () -> {
            String query = ex.getRequestURI().getQuery();
            int floor = 1;
            int startLevel = 1;
            if (query != null) {
                for (String part : query.split("&")) {
                    String[] kv = part.split("=");
                    if (kv.length == 2) {
                        try {
                            if ("floor".equals(kv[0])) floor = Integer.parseInt(kv[1]);
                            if ("level".equals(kv[0])) startLevel = Integer.parseInt(kv[1]);
                        } catch (NumberFormatException ignored) {}
                    }
                }
            }
            GameEngine preview = new GameEngine(floor, startLevel, 0, false, (h, w) -> {});
            sendJson(ex, 200, preview.serializeFrameJson());
        }));

        server.createContext("/api/session/start", ex -> handle(ex, () -> {
            if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                sendJson(ex, 405, "{\"error\":\"POST required\"}");
                return;
            }
            String body = readBody(ex);
            Map<String, Object> req = JsonUtil.parseObject(body);
            String code = JsonUtil.getString(req, "code", "");
            int floor = JsonUtil.getInt(req, "floor", 1);
            int startLevel = JsonUtil.getInt(req, "startLevel", 1);
            int startXp = JsonUtil.getInt(req, "startXp", 0);
            boolean unlockAll = JsonUtil.getBool(req, "unlockAll", false);

            JavaBrainCompiler.CompileResult res = JavaBrainCompiler.compile(code);
            if (!res.success()) {
                String json = "{\"compiled\":false,\"compileMs\":" + res.compileMs()
                    + ",\"diagnostics\":" + res.diagnosticsJson() + "}";
                sendJson(ex, 200, json);
                return;
            }

            String sessionId = UUID.randomUUID().toString();
            GameEngine engine = new GameEngine(floor, startLevel, startXp, unlockAll, res.brain());
            String initialFrame = engine.getInitialFrameJson();

            SESSIONS.put(sessionId, engine);
            SESSION_ORDER.addLast(sessionId);
            while (SESSION_ORDER.size() > MAX_SESSIONS) {
                String oldest = SESSION_ORDER.pollFirst();
                if (oldest != null) SESSIONS.remove(oldest);
            }

            String json = "{\"compiled\":true,\"compileMs\":" + res.compileMs()
                + ",\"diagnostics\":" + res.diagnosticsJson()
                + ",\"sessionId\":" + JsonUtil.escape(sessionId)
                + ",\"frame\":" + initialFrame + "}";
            sendJson(ex, 200, json);
        }));

        server.createContext("/api/session/step", ex -> handle(ex, () -> {
            if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
                sendJson(ex, 405, "{\"error\":\"POST required\"}");
                return;
            }
            String body = readBody(ex);
            Map<String, Object> req = JsonUtil.parseObject(body);
            String sessionId = JsonUtil.getString(req, "sessionId", "");
            int count = Math.max(1, Math.min(16, JsonUtil.getInt(req, "count", 1)));

            GameEngine engine = SESSIONS.get(sessionId);
            if (engine == null) {
                sendJson(ex, 404, "{\"error\":\"Session expired or not found\"}");
                return;
            }

            StringBuilder frames = new StringBuilder("[");
            synchronized (engine) {
                for (int i = 0; i < count; i++) {
                    if (i > 0) frames.append(',');
                    frames.append(engine.stepTickJson());
                    if (!"RUNNING".equals(engine.getStatus())) {
                        break;
                    }
                }
            }
            frames.append(']');

            String json = "{\"status\":" + JsonUtil.escape(engine.getStatus())
                + ",\"frames\":" + frames + "}";
            sendJson(ex, 200, json);
        }));

        // Static frontend fallback
        server.createContext("/", ex -> handle(ex, () -> serveStatic(ex, staticDir)));

        server.start();
        System.out.println("BYTECRYPT Java 21 Engine running at http://localhost:" + port);
        System.out.println("Static frontend directory: " + staticDir);
    }

    @FunctionalInterface
    private interface Handler {
        void run() throws IOException;
    }

    private static void handle(HttpExchange ex, Handler handler) throws IOException {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return;
        }
        try {
            handler.run();
        } catch (Exception e) {
            e.printStackTrace();
            sendJson(ex, 500, "{\"error\":" + JsonUtil.escape(e.getMessage()) + "}");
        }
    }

    private static void serveStatic(HttpExchange ex, Path staticDir) throws IOException {
        String reqPath = ex.getRequestURI().getPath();
        if (reqPath == null || reqPath.equals("/")) reqPath = "/index.html";
        Path file = staticDir.resolve(reqPath.substring(1)).normalize();
        if (!file.startsWith(staticDir) || !Files.exists(file) || Files.isDirectory(file)) {
            file = staticDir.resolve("index.html");
        }
        if (!Files.exists(file)) {
            sendText(ex, 404, "Frontend not built yet. Run npm run build in frontend/ or open Vite dev server.");
            return;
        }
        byte[] bytes = Files.readAllBytes(file);
        ex.getResponseHeaders().set("Content-Type", contentType(file.toString()));
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String contentType(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith(".html")) return "text/html; charset=utf-8";
        if (p.endsWith(".js") || p.endsWith(".mjs")) return "application/javascript; charset=utf-8";
        if (p.endsWith(".css")) return "text/css; charset=utf-8";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".json")) return "application/json; charset=utf-8";
        if (p.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    private static String readBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void sendJson(HttpExchange ex, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendText(HttpExchange ex, int code, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}
