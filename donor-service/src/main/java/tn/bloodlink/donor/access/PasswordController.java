package tn.bloodlink.donor.access;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Forgot password (public) and change password (logged in). NEW routes under /api/v1/access/password. */
@RestController
@RequestMapping("/api/v1/access/password")
public class PasswordController {
    public record ForgotRequest(String role, String code, String email) { }
    public record ChangeRequest(String current, String next) { }

    private final AccountService accounts;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final MailPort mail;

    public PasswordController(AccountService accounts, CredentialRepository credentials, PasswordHasher hasher, MailPort mail) {
        this.accounts = accounts; this.credentials = credentials; this.hasher = hasher; this.mail = mail;
    }

    /** Always answers 202 with the same body, so nobody can test which accounts exist. */
    @PostMapping("/forgot")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> forgot(@RequestBody ForgotRequest r) {
        if (r != null && r.role() != null && r.email() != null) {
            String role = r.role().toUpperCase();
            // v6: the code is optional; without it, the e-mail alone designates the account.
            (r.code() == null || r.code().isBlank() ? accounts.byEmail(role, r.email().trim()) : accounts.identity(role, r.code().trim(), r.email().trim())).ifPresent(id -> {
                String temp = hasher.temporary();
                Credential c = credentials.findByRoleAndCodeIgnoreCase(role, id.code()).orElse(new Credential(role, id.code(), ""));
                c.setPasswordHash(hasher.hash(temp));
                credentials.save(c);
                mail.send(id.email(), "BloodLink : votre nouveau mot de passe", "Votre nouveau mot de passe : " + temp + "\nChangez-le après connexion.");
            });
        }
        return Map.of("status", "If the account exists, a new password was sent by e-mail.");
    }

    @PostMapping("/change")
    public Map<String, String> change(@RequestAttribute("access.claims") AccessToken.Claims who, @RequestBody ChangeRequest r) {
        if (r == null || r.current() == null || r.next() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "current and next are required");
        if (r.next().length() < 8) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "next must have at least 8 characters");
        Credential c = credentials.findByRoleAndCodeIgnoreCase(who.role(), who.code())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong password"));
        if (!hasher.matches(r.current(), c.getPasswordHash())) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong password");
        c.setPasswordHash(hasher.hash(r.next()));
        credentials.save(c);
        return Map.of("status", "Password changed");
    }
}
