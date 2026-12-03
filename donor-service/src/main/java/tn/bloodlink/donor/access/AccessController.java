package tn.bloodlink.donor.access;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Login with code + e-mail + password, and creation of the donor's code/location/password. NEW routes under /api/v1/access. */
@RestController
@RequestMapping("/api/v1/access")
public class AccessController {
    public record LoginRequest(String role, String code, String email, String password, String cin) { }
    public record LoginResponse(String token, String role, String code, String name, String city) { }
    public record ProfileRequest(Long donorId, String city, String password) { }
    public record ProfileResponse(Long donorId, String code, String city) { }

    private final AccessToken tokens;
    private final AccountService accounts;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final DonorProfileRepository profiles;
    private final DonorLookupRepository donors;
    private final NotificationService notices;

    public AccessController(AccessToken tokens, AccountService accounts, CredentialRepository credentials, PasswordHasher hasher,
            DonorProfileRepository profiles, DonorLookupRepository donors, NotificationService notices) {
        this.tokens = tokens; this.accounts = accounts; this.credentials = credentials; this.hasher = hasher;
        this.profiles = profiles; this.donors = donors; this.notices = notices;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest r) {
        if (r == null || r.role() == null || r.email() == null || r.password() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role, code, email and password are required");
        String role = r.role().toUpperCase();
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
        return new LoginResponse(tokens.issue(role, id.code(), id.name()), role, id.code(), id.name(), id.city());
    }

    /** Gives an existing donor a unique code, a city and a password (8 characters at least). Same openness as the existing public donor sign-up. */
    @PostMapping("/donor-profiles")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CREATED)
    public ProfileResponse createProfile(@RequestBody ProfileRequest r) {
        if (r == null || r.donorId() == null || r.city() == null || r.password() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "donorId, city and password are required");
        if (r.password().length() < 8) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "password must have at least 8 characters");
        if (!donors.existsById(r.donorId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Donor not found");
        if (profiles.findByDonorId(r.donorId()).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Donor already has a code");
        double[] xy = TunisianCities.find(r.city()).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "unknown city"));
        String code = "D-" + (1000 + r.donorId());
        profiles.save(new DonorProfile(r.donorId(), code, r.city(), xy[0], xy[1]));
        credentials.save(new Credential("DONOR", code, hasher.hash(r.password())));
        // Welcome e-mail (fire-and-forget: never blocks the sign-up).
        donors.findById(r.donorId()).ifPresent(d -> notices.accountCreated(d.getEmail(), d.getFullName(), code, "donneur", false));
        return new ProfileResponse(r.donorId(), code, r.city());
    }

    private static ResponseStatusException bad() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong code, e-mail or password");
    }
}
