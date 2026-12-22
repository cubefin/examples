package io.cubefin.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AppTest {
    private static HttpServer server;
    private static final HttpClient client = HttpClient.newHttpClient();

    @BeforeAll
    static void start() throws Exception {
        server = App.start("127.0.0.1", 0);
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    @org.junit.jupiter.api.Test
    void page() throws Exception {
        var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
        var response = client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        assertTrue(response.body().contains("CubeFin"));
    }

    // 테스트에는 Java Agent가 없으므로 trace ID는 비어 있는 값(0)이다. 경로와 상태만 검사한다.
    @ParameterizedTest
    @CsvSource({"/hello,200", "/fail,500", "/not-found,404"})
    void routes(String path, int status) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
        var response = client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode());
        if (status != 404) {
            assertTrue(response.body().contains("\"language\":\"Java\""), response.body());
            assertTrue(response.body().contains("\"route\":\"" + path + "\""), response.body());
            assertTrue(response.body().contains("\"status\":" + status), response.body());
        }
    }
}
