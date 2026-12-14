package tn.bloodlink.donor.access;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Signed token (HMAC-SHA256, JDK only, no new dependency).
 * Format: base64url(role|code|name|expiryEpochSeconds|sessionVersion) + "." + base64url(signature).
 * Secret: property bloodlink.access.secret (env BLOODLINK_ACCESS_SECRET). If empty, a random secret is made at startup
 * (tokens then stop working after a restart). No secret is stored in the repository.
 */
@Component
public class AccessToken {
    public record Claims(String role, String code, String name, String sessionVersion) { }

    private final byte[] secret;
    private final long ttlSeconds;

    public AccessToken(@Value("${bloodlink.access.secret:}") String configured,
            @Value("${bloodlink.access.ttl-seconds:28800}") long ttlSeconds) {
        if (configured == null || configured.isBlank()) {
            byte[] b = new byte[32];
            new SecureRandom().nextBytes(b);
            this.secret = b;
        } else {
            this.secret = configured.getBytes(StandardCharsets.UTF_8);
        }
        this.ttlSeconds = ttlSeconds;
    }

    public String issue(String role, String code, String name, String sessionVersion) {
        String payload = role + "|" + code + "|" + name.replace("|", " ") + "|" + (Instant.now().getEpochSecond() + ttlSeconds) + "|" + sessionVersion;
        String p = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return p + "." + sign(p);
    }

    public Optional<Claims> verify(String token) {
        try {
            int dot = token.indexOf('.');
            if (dot < 1) return Optional.empty();
            String p = token.substring(0, dot);
            if (!MessageDigest.isEqual(sign(p).getBytes(StandardCharsets.UTF_8), token.substring(dot + 1).getBytes(StandardCharsets.UTF_8)))
                return Optional.empty();
            String[] f = new String(Base64.getUrlDecoder().decode(p), StandardCharsets.UTF_8).split("\\|", -1);
            if (f.length != 5 || Long.parseLong(f[3]) < Instant.now().getEpochSecond()) return Optional.empty();
            return Optional.of(new Claims(f[0], f[1], f[2], f[4]));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
