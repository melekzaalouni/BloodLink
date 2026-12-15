package tn.bloodlink.api_gateway;

import java.net.InetSocketAddress;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Replace any incoming value with the gateway's direct socket peer. */
@Component
public class ClientAddressFilter implements GlobalFilter {
    static final String HEADER = "X-BloodLink-Client-IP";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        InetSocketAddress peer = exchange.getRequest().getRemoteAddress();
        var request = exchange.getRequest().mutate().headers(headers -> {
            headers.remove(HEADER);
            headers.remove("Forwarded");
            headers.remove("X-Forwarded-For");
            if (peer != null && peer.getAddress() != null) {
                headers.set(HEADER, peer.getAddress().getHostAddress().split("%", 2)[0]);
            }
        }).build();
        return chain.filter(exchange.mutate().request(request).build());
    }
}
