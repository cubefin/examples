package io.cubefin.example;

import com.sun.net.httpserver.HttpServer;
import io.opentelemetry.api.trace.Span;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public final class App {
    private static final Set<String> ROUTES = Set.of("/", "/hello", "/fail");

    private App() {}

    public static void main(String[] args) throws IOException {
        String host = System.getenv().getOrDefault("APP_HOST", "127.0.0.1");
        int port = Integer.parseInt(System.getenv().getOrDefault("APP_PORT", "8082"));
        start(host, port);
    }

    /** Starts the example server. Port 0 picks a free port. Spans come from the OpenTelemetry Java Agent. */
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
                String row = row(route, status) + "\n";
                System.out.print(row);
                byte[] body = row.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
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

    static String row(String route, int status) {
        var context = Span.current().getSpanContext();
        return """
                {"message":"request handled","route":"%s","status":%d,"trace_id":"%s","span_id":"%s"}"""
                .formatted(route, status, context.getTraceId(), context.getSpanId());
    }
}
