import com.sun.net.httpserver.HttpServer;
import io.opentelemetry.api.trace.Span;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

class App {
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("APP_PORT", "8082"));
        var server = HttpServer.create(new InetSocketAddress(System.getenv().getOrDefault("APP_HOST", "127.0.0.1"), port), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                String route = exchange.getRequestURI().getPath();
                if (!exchange.getRequestMethod().equals("GET")
                        || !(route.equals("/") || route.equals("/hello") || route.equals("/fail"))) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                int status = route.equals("/fail") ? 500 : 200;
                var context = Span.current().getSpanContext();
                String row = """
                        {"message":"request handled","route":"%s","status":%d,"trace_id":"%s","span_id":"%s"}
                        """.formatted(route, status, context.getTraceId(), context.getSpanId());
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
    }
}
