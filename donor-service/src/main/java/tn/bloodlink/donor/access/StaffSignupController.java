package tn.bloodlink.donor.access;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * PUBLIC. A doctor / staff member of an already validated hospital or blood bank creates their own account (own e-mail, own password).
 * The e-mail must be unique across institutions, staff and waiting requests. By default the account waits (PENDING) until the institution account
 * or the administrator validates it; set bloodlink.access.staff-auto-approve=true (env BLOODLINK_ACCESS_STAFF_AUTO_APPROVE) to activate at once.
 */
@RestController
@RequestMapping("/api/v1/access")
public class StaffSignupController {
    public record Institution(String code, String name, String city) { }
    public record Signup(String kind, String placeCode, String name, String email, String password, String workCode, String cin) { }
    private static final int MAX_STAFF = 50;
    private final PlaceRepository places;
    private final StaffMemberRepository staff;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final AccountService accounts;
    private final boolean autoApprove;
    private final WorkCodePolicy workCodes;
    private final DonorLookupRepository donorRepo;
    private final NotificationService notices;
    private final AuthRateLimits limits;
    private final ClientAddress clients;
    @Value("${bloodlink.access.cin-required:true}")
    private boolean cinRequired;

    public StaffSignupController(PlaceRepository places, StaffMemberRepository staff, CredentialRepository credentials, PasswordHasher hasher, AccountService accounts, WorkCodePolicy workCodes, DonorLookupRepository donorRepo,
            NotificationService notices, AuthRateLimits limits, ClientAddress clients, @Value("${bloodlink.access.staff-auto-approve:false}") boolean autoApprove) {
        this.places = places; this.staff = staff; this.credentials = credentials; this.hasher = hasher; this.accounts = accounts; this.workCodes = workCodes; this.donorRepo = donorRepo; this.notices = notices; this.autoApprove = autoApprove; this.limits = limits; this.clients = clients;
    }

    /** Names and cities of the validated institutions, so a person can pick theirs. No e-mail, no contact. */
    @GetMapping("/institutions")
    public List<Institution> institutions(@RequestParam String kind) {
        return places.findByKindOrderByName(kind(kind)).stream().map(p -> new Institution(p.getCode(), p.getName(), p.getCity())).toList();
    }

    @PostMapping("/staff-signup")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, String> signup(@RequestBody Signup s, HttpServletRequest request) {
        limits.require("staff-signup", clients.from(request), 30, 60_000);
        if (s == null) throw bad("form is required");
        Place.Kind kind = kind(s.kind());
        String name = s.name() == null ? "" : s.name().strip(), email = s.email() == null ? "" : s.email().strip(), pw = s.password() == null ? "" : s.password();
        if (name.length() < 3 || name.length() > 120) throw bad("name is required (3 to 120 characters)");
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") || email.length() > 150) throw bad("email is not valid");
        if (pw.length() < 8 || pw.length() > 72) throw bad("password must have 8 to 72 characters");
        String cin = s.cin() == null || s.cin().isBlank() ? null : s.cin().strip();
        if (cin == null && cinRequired) throw bad("cin is required (8 digits)");
        if (cin != null && !cin.matches("^[0-9]{8}$")) throw bad("cin must be exactly 8 digits");
        Place p = s.placeCode() == null ? null : places.findByKindAndCodeIgnoreCase(kind, s.placeCode().strip()).orElse(null);
        if (p == null) throw bad("unknown institution");
        if (s.workCode() == null || s.workCode().strip().length() != SharedWorkCodePolicy.LENGTH) throw bad("work code must have exactly 8 characters");
        if (workCodes.tooManyFailures(p)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong work codes, wait a minute");
        if (!workCodes.accepts(p, name, email, s.workCode())) { workCodes.recordFailure(p); throw new ResponseStatusException(HttpStatus.FORBIDDEN, "work code is not valid for this institution"); }
        if (accounts.emailTaken(email)) throw new ResponseStatusException(HttpStatus.CONFLICT, "This e-mail already has an account");
        if (staff.countByRoleAndPlaceCodeIgnoreCase(kind.name(), p.getCode()) >= MAX_STAFF) throw new ResponseStatusException(HttpStatus.CONFLICT, "Staff limit reached");
        if (cin != null && (staff.existsByCin(cin) || donorRepo.existsByCin(cin))) throw new ResponseStatusException(HttpStatus.CONFLICT, "This CIN already has an account");
        int n = 1;
        while (staff.existsByCodeIgnoreCase(p.getCode() + "-S" + n)) n++;
        String code = p.getCode() + "-S" + n;
        String status = autoApprove ? "ACTIVE" : "PENDING";
        StaffMember sm = new StaffMember(kind.name(), p.getCode(), code, name, email, status);
        sm.setCin(cin);
        staff.save(sm);
        credentials.save(new Credential(kind.name(), code, hasher.hash(pw)));
        // Welcome e-mail (fire-and-forget: never blocks the sign-up).
        notices.accountCreated(email, name, code, kind == Place.Kind.HOSPITAL ? "hôpital" : "banque de sang", "PENDING".equals(status));
        return Map.of("code", code, "status", status);
    }

    private static Place.Kind kind(String k) {
        try { return Place.Kind.valueOf(String.valueOf(k).toUpperCase()); } catch (IllegalArgumentException e) { throw bad("kind must be HOSPITAL or BANK"); }
    }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
