package tn.bloodlink.donor.access;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/access/password")
public class PasswordController {
    public record ForgotRequest(String role, String code, String email) { }
    public record ResetRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
            @NotBlank @Size(min = 8, max = 72) String next) { }
    public record ChangeRequest(@NotBlank @Size(max = 256) String current, @NotBlank @Size(min = 8, max = 72) String next) { }
    private static final Map<String, String> ACCEPTED = Map.of("status", "If the account exists, a reset link will be sent by e-mail.");

    private final PasswordResetService passwords;
    private final AuthRateLimits limits;
    private final ClientAddress clients;

    public PasswordController(PasswordResetService passwords, AuthRateLimits limits, ClientAddress clients) {
        this.passwords = passwords;
        this.limits = limits; this.clients = clients;
    }

    /** For any account, including a missing or throttled one, return the same response. */
    @PostMapping("/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> forgot(@RequestBody ForgotRequest r, HttpServletRequest req) {
        if (r == null || r.role() == null || r.email() == null || r.email().length() > 254
                || (r.code() != null && r.code().length() > 30)) return ACCEPTED;
        String role = r.role().strip().toUpperCase(Locale.ROOT);
        String email = r.email().strip().toLowerCase(Locale.ROOT);
        if (Set.of("DONOR", "HOSPITAL", "BANK").contains(role)
                && limits.allow("forgot-client", clients.from(req), 30, 60_000)
                && limits.allow("forgot-account", role + ":" + email, 3, 900_000)) {
            passwords.request(role, r.code(), email);
        }
        return ACCEPTED;
    }

    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody ResetRequest r, HttpServletRequest req) {
        limits.require("reset-client", clients.from(req), 60, 60_000);
        passwords.reset(r.token(), r.next());
    }

    @PostMapping("/change")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void change(@RequestAttribute("access.claims") AccessToken.Claims who, @Valid @RequestBody ChangeRequest r) {
        limits.require("change-account", who.role() + ":" + who.code(), 8, 60_000);
        passwords.change(who, r.current(), r.next());
    }
}
