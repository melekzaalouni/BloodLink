package tn.bloodlink.donor.access;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Login with role, e-mail, password, and the account's optional code. */
@RestController
@RequestMapping("/api/v1/access")
public class AccessController {
    public record LoginRequest(String role, String code, String email, String password, String cin) { }
    public record LoginResponse(String token, String role, String code, String name, String city) { }

    private final AccessToken tokens;
    private final AccountService accounts;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final AuthRateLimits limits;
    private final ClientAddress clients;
    private final LoginBackoff backoff;
    private final NotificationService notices;

    public AccessController(AccessToken tokens, AccountService accounts, CredentialRepository credentials, PasswordHasher hasher,
            AuthRateLimits limits, ClientAddress clients, LoginBackoff backoff, NotificationService notices) {
        this.tokens = tokens; this.accounts = accounts; this.credentials = credentials; this.hasher = hasher;
        this.limits = limits; this.clients = clients; this.backoff = backoff; this.notices = notices;
    }

    @PostMapping("/login")
    @ApiResponse(responseCode = "200", description = "Signed in",
            content = @Content(schema = @Schema(implementation = LoginResponse.class)))
    public Object login(@RequestBody LoginRequest r, HttpServletRequest request) {
        if (r == null || r.role() == null || r.email() == null || r.email().length() > 254 || r.password() == null || r.password().length() > 256
                || (r.code() != null && r.code().length() > 30))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role, e-mail and password are required");
        String role = r.role().strip().toUpperCase(Locale.ROOT);
        if (!Set.of("DONOR", "HOSPITAL", "BANK").contains(role)) throw bad();
        limits.require("login", clients.from(request), 120, 60_000);
        String email = r.email().strip();
        String account = role + ":" + email.toLowerCase(Locale.ROOT);
        String code = r.code() == null ? "" : r.code().trim();
        // v6: the code is optional for every role; without it, the e-mail alone designates the account.
        AccountService.Identity id = (code.isEmpty() ? accounts.byEmail(role, email) : accounts.identity(role, code, email)).orElse(null);
        if (id == null) return backoff.reject(account, bad());
        // CIN + e-mail + password: when the account has a CIN, the CIN typed must be the same. Accounts without CIN (old ones, institutions) still log in without it.
        String have = accounts.cinOf(role, id.code());
        if (have != null && !have.equals(r.cin() == null ? "" : r.cin().strip())) return backoff.reject(account, bad());
        Credential c = credentials.findByRoleAndCodeIgnoreCase(role, id.code()).orElse(null);
        if (c == null || !hasher.matches(r.password(), c.getPasswordHash())) return backoff.reject(account, bad());
        backoff.clear(account);
        if (accounts.isPendingStaff(role, id.code())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account waiting for validation");
        notices.loginNotice(email, id.name()); // fire-and-forget: never blocks the login
        return new LoginResponse(tokens.issue(role, id.code(), id.name(), c.getSessionVersion()), role, id.code(), id.name(), id.city());
    }

    private static ResponseStatusException bad() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong code, e-mail or password");
    }
}
