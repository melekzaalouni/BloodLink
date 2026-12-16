package tn.bloodlink.donor.access;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Standalone use trusts only the socket; only a configured gateway may supply the private header. */
@Component
class ClientAddress {
    static final String HEADER = "X-BloodLink-Client-IP";
    private final String gateway;

    ClientAddress(@Value("${bloodlink.access.trusted-gateway-ip:}") String gateway) {
        this.gateway = literal(gateway);
        if (!gateway.isBlank() && this.gateway == null) {
            throw new IllegalArgumentException("BLOODLINK_ACCESS_TRUSTED_GATEWAY_IP must be one numeric IP address");
        }
    }

    String from(HttpServletRequest request) {
        String peer = literal(request.getRemoteAddr());
        if (gateway != null && gateway.equals(peer)) {
            var values = request.getHeaders(HEADER);
            if (values.hasMoreElements()) {
                String client = literal(values.nextElement());
                if (client != null && !values.hasMoreElements()) return client;
            }
        }
        return peer == null ? "unknown" : peer;
    }

    private static String literal(String value) {
        if (value == null || value.length() > 45) return null;
        // Restrict to numeric literals before calling InetAddress, which can otherwise look up hostnames.
        if (value.indexOf(':') >= 0) {
            if (!value.matches("[0-9a-fA-F:.]+")) return null;
        } else if (!value.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            return null;
        }
        try {
            return InetAddress.getByName(value).getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }
}
