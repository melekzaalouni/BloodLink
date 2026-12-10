package tn.bloodlink.donor.access;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import org.springframework.stereotype.Component;

/** PBKDF2-HMAC-SHA256 (JDK only). Stored as iterations:salt:hash (Base64). */
@Component
public class PasswordHasher {
    private static final int ITER = 120_000;
    private final SecureRandom random = new SecureRandom();

    public String hash(String password) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        return ITER + ":" + Base64.getEncoder().encodeToString(salt) + ":" + Base64.getEncoder().encodeToString(derive(password, salt, ITER));
    }

    public boolean matches(String password, String stored) {
        try {
            String[] p = stored.split(":");
            byte[] expected = Base64.getDecoder().decode(p[2]);
            return MessageDigest.isEqual(expected, derive(password, Base64.getDecoder().decode(p[1]), Integer.parseInt(p[0])));
        } catch (Exception e) {
            return false;
        }
    }

    /** Random temporary password for "forgot password". */
    public String temporary() {
        return "Temp" + (1000 + random.nextInt(9000)) + Long.toString(random.nextLong() & 0xFFFFFL, 36);
    }

    private static byte[] derive(String password, byte[] salt, int iterations) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new PBEKeySpec(password.toCharArray(), salt, iterations, 256)).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
