package tn.bloodlink.donor.access;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PasswordResetService {
    private static final Duration TTL = Duration.ofMinutes(30);
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final AccountService accounts;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final NotificationService notices;
    private final URI frontend;

    @org.springframework.beans.factory.annotation.Autowired
    public PasswordResetService(AccountService accounts, CredentialRepository credentials, PasswordHasher hasher,
            NotificationService notices, @Value("${bloodlink.access.reset-frontend-url:}") String frontend) {
        this(accounts, credentials, hasher, notices, frontend, Clock.systemUTC());
    }

    PasswordResetService(AccountService accounts, CredentialRepository credentials, PasswordHasher hasher,
            NotificationService notices, String frontend, Clock clock) {
        this.accounts = accounts;
        this.credentials = credentials;
        this.hasher = hasher;
        this.notices = notices;
        this.frontend = resetBase(frontend);
        this.clock = clock;
    }

    @Transactional
    public void request(String role, String code, String email) {
        if (frontend == null || !notices.canSendEmail()) return; // Not enabled until explicitly configured.
        (code == null || code.isBlank() ? accounts.byEmail(role, email) : accounts.identity(role, code.strip(), email))
                .flatMap(id -> credentials.findLockedByRoleAndCodeIgnoreCase(role, id.code()))
                .ifPresent(credential -> {
                    Instant now = clock.instant();
                    if (credential.hasLiveReset(now)) return; // Repeated requests do not invalidate an e-mailed link.
                    accounts.identity(role, credential.getCode(), email).ifPresent(id -> {
                        byte[] bytes = new byte[32];
                        random.nextBytes(bytes);
                        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
                        credential.issueReset(digest(token), now.plus(TTL), id.email());
                        String link = frontend.toASCIIString() + "#/reinitialiser?token=" + token;
                        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                            @Override public void afterCommit() { notices.passwordReset(id.email(), link); }
                        });
                    });
                });
    }

    @Transactional
    public void reset(String token, String next) {
        // The same credential row is locked until commit. Concurrent redemptions cannot both succeed.
        Credential credential = credentials.findLockedByResetDigest(digest(token))
                .filter(c -> c.hasLiveReset(clock.instant()))
                .filter(c -> accounts.identity(c.getRole(), c.getCode(), c.getResetEmail()).isPresent())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired reset link"));
        credential.changePassword(hasher.hash(next));
    }

    @Transactional
    public void change(AccessToken.Claims who, String current, String next) {
        Credential credential = credentials.findLockedByRoleAndCodeIgnoreCase(who.role(), who.code())
                .filter(c -> c.getSessionVersion().equals(who.sessionVersion()) && hasher.matches(current, c.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong password"));
        credential.changePassword(hasher.hash(next));
    }

    private static URI resetBase(String value) {
        if (value == null || value.isBlank()) return null;
        URI uri = URI.create(value.strip());
        String host = uri.getHost();
        boolean localHttp = "http".equalsIgnoreCase(uri.getScheme()) && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host));
        if (host == null || (!"https".equalsIgnoreCase(uri.getScheme()) && !localHttp)
                || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Reset frontend URL must be HTTPS (or localhost HTTP), with no query, fragment, or credentials");
        }
        return uri;
    }

    static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
