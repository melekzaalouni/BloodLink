package tn.bloodlink.donor.access;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientAddressTest {
    private static final String GATEWAY = "192.0.2.2";
    private final ClientAddress addresses = new ClientAddress(GATEWAY);

    private static MockHttpServletRequest request(String peer, String... values) {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr(peer);
        for (String value : values) request.addHeader(ClientAddress.HEADER, value);
        return request;
    }

    @Test void gatewayClientsHaveIndependentBudgets() {
        var clientA = request(GATEWAY, "198.51.100.10");
        var clientB = request(GATEWAY, "198.51.100.11");
        var limits = new AuthRateLimits(() -> 0L);
        assertThat(limits.allow("forgot-client", addresses.from(clientA), 1, 60_000)).isTrue();
        assertThat(limits.allow("forgot-client", addresses.from(clientA), 1, 60_000)).isFalse();
        assertThat(limits.allow("forgot-client", addresses.from(clientB), 1, 60_000)).isTrue();
    }

    @Test void onlyTheConfiguredPeerMaySupplyExactlyOneNumericAddress() {
        assertThat(addresses.from(request("192.0.2.3", "198.51.100.10"))).isEqualTo("192.0.2.3");
        assertThat(addresses.from(request(GATEWAY, "198.51.100.10", "198.51.100.11"))).isEqualTo(GATEWAY);
        assertThat(addresses.from(request(GATEWAY, "client.example.test"))).isEqualTo(GATEWAY);
        assertThat(addresses.from(request(GATEWAY))).isEqualTo(GATEWAY);
        assertThat(addresses.from(request(GATEWAY, "2001:db8::10"))).isEqualTo(
                addresses.from(request(GATEWAY, "2001:db8:0:0:0:0:0:10")));
        assertThat(new ClientAddress("").from(request(GATEWAY, "198.51.100.10"))).isEqualTo(GATEWAY);
    }
}
