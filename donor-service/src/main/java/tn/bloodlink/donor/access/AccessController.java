package tn.bloodlink.donor.access;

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
    private final NotificationService notices;

    public AccessController(AccessToken tokens, AccountService accounts, CredentialRepository credentials, PasswordHasher hasher,
            AuthRateLimits limits, NotificationService notices) {
        this.tokens = tokens; this.accounts = accounts; this.credentials = credentials; this.hasher = hasher;
        this.limits = limits; this.notices = notices;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest r, HttpServletRequest request) {
        if (r == null || r.role() == null || r.email() == null || r.email().length() > 254 || r.password() == null || r.password().length() > 256
                || (r.code() != null && r.code().length() > 30))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role, e-mail and password are required");
        String role = r.role().strip().toUpperCase(Locale.ROOT);
        if (!Set.of("DONOR", "HOSPITAL", "BANK").contains(role)) throw bad();
        limits.require("login", request.getRemoteAddr(), 120, 60_000);
        limits.require("login-account", role + ":" + r.email().strip().toLowerCase(Locale.ROOT), 8, 60_000);
        String code = r.code() == null ? "" : r.code().trim();
        // v6: the code is optional for every role; without it, the e-mail alone designates the account.
        AccountService.Identity id = (code.isEmpty() ? accounts.byEmail(role, r.email().trim()) : accounts.identity(role, code, r.email().trim())).orElseThrow(AccessController::bad);
        // CIN + e-mail + password: when the account has a CIN, the CIN typed must be the same. Accounts without CIN (old ones, institutions) still log in without it.
        String have = accounts.cinOf(role, id.code());
        if (have != null && !have.equals(r.cin() == null ? "" : r.cin().strip())) throw bad();
        Credential c = credentials.findByRoleAndCodeIgnoreCase(role, id.code()).orElseThrow(AccessController::bad);
        if (!hasher.matches(r.password(), c.getPasswordHash())) throw bad();
        if (accounts.isPendingStaff(role, id.code())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account waiting for validation");
        notices.loginNotice(r.email().trim(), id.name()); // fire-and-forget: never blocks the login
        return new LoginResponse(tokens.issue(role, id.code(), id.name(), c.getSessionVersion()), role, id.code(), id.name(), id.city());
    }

    private static ResponseStatusException bad() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong code, e-mail or password");
    }
}
