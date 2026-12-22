package io.cubefin.example;

import com.sun.net.httpserver.HttpServer;
import io.opentelemetry.api.trace.Span;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public final class App {
    private static final Set<String> ROUTES = Set.of("/", "/hello", "/fail");
    private static final byte[] PAGE = page();
    private static final String HOST = host();

    private App() {}

    public static void main(String[] args) throws IOException {
        String host = System.getenv().getOrDefault("APP_HOST", "127.0.0.1");
        int port = Integer.parseInt(System.getenv().getOrDefault("APP_PORT", "8082"));
        start(host, port);
    }

    /**
     * Starts the example server. Port 0 picks a free port. Spans come from the OpenTelemetry Java Agent.
     * / returns the example page. /hello and /fail return JSON with the trace ID.
     */
    public static HttpServer start(String host, int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                String route = exchange.getRequestURI().getPath();
                if (!exchange.getRequestMethod().equals("GET") || !ROUTES.contains(route)) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                int status = route.equals("/fail") ? 500 : 200;
                System.out.print(row(route, status) + "\n");
                byte[] body;
                if (route.equals("/")) {
                    body = PAGE;
                    exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
                } else {
                    body = json(route, status).getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                }
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
            } catch (RuntimeException | Error e) {
                e.printStackTrace(System.err);
                throw e;
            }
        });
        server.start();
        return server;
    }

    static String json(String route, int status) {
        var context = Span.current().getSpanContext();
        String message = status >= 500 ? "intentional error" : "Java example is running";
        return """
                {"language":"Java","route":"%s","status":%d,"message":"%s","host":"%s","trace_id":"%s","span_id":"%s"}"""
                .formatted(route, status, message, HOST, context.getTraceId(), context.getSpanId());
    }

    private static byte[] page() {
        try (InputStream in = App.class.getResourceAsStream("/index.html")) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String host() {
        String name = System.getenv("HOSTNAME");
        if (name != null && !name.isBlank()) return name;
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (IOException e) {
            return "unknown";
        }
    }

    static String row(String route, int status) {
        var context = Span.current().getSpanContext();
        return """
                {"message":"request handled","route":"%s","status":%d,"trace_id":"%s","span_id":"%s"}"""
                .formatted(route, status, context.getTraceId(), context.getSpanId());
    }
}
