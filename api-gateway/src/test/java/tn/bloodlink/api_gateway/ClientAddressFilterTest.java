package tn.bloodlink.api_gateway;

import java.net.InetSocketAddress;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;

class ClientAddressFilterTest {
    @Test void downstreamIdentityIsTheDirectPeerAndForwardingMetadataIsRemoved() {
        var request = MockServerHttpRequest.post("/api/v1/access/login")
                .remoteAddress(new InetSocketAddress("192.0.2.10", 1234))
                .header(ClientAddressFilter.HEADER, "198.51.100.1", "198.51.100.2")
                .header("Forwarded", "for=198.51.100.3")
                .header("X-Forwarded-For", "198.51.100.3").build();
        new ClientAddressFilter().filter(MockServerWebExchange.from(request), exchange -> {
            var headers = exchange.getRequest().getHeaders();
            assertThat(headers.get(ClientAddressFilter.HEADER)).containsExactly("192.0.2.10");
            assertThat(headers.containsKey("Forwarded")).isFalse();
            assertThat(headers.containsKey("X-Forwarded-For")).isFalse();
            return Mono.empty();
        }).block();
    }
}
