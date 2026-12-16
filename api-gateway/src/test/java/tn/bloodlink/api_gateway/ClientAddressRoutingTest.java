package tn.bloodlink.api_gateway;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClientAddressRoutingTest {
    private static final HttpServer DOWNSTREAM = downstream();
    @LocalServerPort int port;

    @DynamicPropertySource static void donorUrl(DynamicPropertyRegistry properties) {
        properties.add("DONOR_SERVICE_URL", () -> "http://127.0.0.1:" + DOWNSTREAM.getAddress().getPort());
    }

    @AfterAll static void stopDownstream() { DOWNSTREAM.stop(0); }

    @Test void routeSendsTheSocketPeerToTheDownstreamService() {
        WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build().post()
                .uri("/api/v1/access/password/forgot")
                .exchange().expectStatus().isOk().expectBody(String.class)
                .isEqualTo("[127.0.0.1]|null|null");
    }

    private static HttpServer downstream() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/api/v1/access/password/forgot", request -> {
                try (request) {
                    var headers = request.getRequestHeaders();
                    byte[] body = (headers.get(ClientAddressFilter.HEADER) + "|" + headers.get("Forwarded")
                            + "|" + headers.get("X-Forwarded-For")).getBytes(StandardCharsets.UTF_8);
                    request.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                    request.sendResponseHeaders(200, body.length);
                    request.getResponseBody().write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
