package tn.bloodlink.donor.access;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * The administrator checks the account requests. One administrator, protected by a secret from the environment
 * (bloodlink.access.admin-password = env BLOODLINK_ACCESS_ADMIN_PASSWORD). Without that secret the administrator space is OFF.
 * Login: POST /api/v1/access/admin/login. Requests: /api/v1/admin/** (role ADMIN, see AccessFilter).
 */
@RestController
public class AdminController {
    public record AdminLogin(String email, String password) { }
    public record StaffAdminView(String code, String name, String email, String role, String placeCode, String placeName, String status, Instant createdAt) { }
    public record Decision(String note) { }
    public record RequestView(Long id, String kind, String institutionName, String city, String contactName, String email,
            String proofNumber, String status, String note, String placeCode, Instant createdAt, Instant decidedAt) { }

    private static final int MAX_FAILS = 5;
    private static final long LOCK_MS = 60_000;
    private final String adminPassword;
    private final String adminEmail;
    private final StaffMemberRepository staffRepo;
    private final AccessToken tokens;
    private final AccountRequestRepository requests;
    private final PlaceRepository places;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final MailPort mail;
    private final WorkCodePolicy workCodes;
    private int fails;
    private long lockedUntil;

    public AdminController(@Value("${bloodlink.access.admin-password:}") String adminPassword, @Value("${bloodlink.access.admin-email:}") String adminEmail, StaffMemberRepository staffRepo, AccessToken tokens, AccountRequestRepository requests,
            PlaceRepository places, CredentialRepository credentials, PasswordHasher hasher, MailPort mail, WorkCodePolicy workCodes) {
        this.workCodes = workCodes;
        this.adminPassword = adminPassword; this.adminEmail = adminEmail.strip(); this.staffRepo = staffRepo; this.tokens = tokens; this.requests = requests; this.places = places;
        this.credentials = credentials; this.hasher = hasher; this.mail = mail;
    }

    @PostMapping("/api/v1/access/admin/login")
    public synchronized Map<String, String> login(@RequestBody AdminLogin r) {
        if (adminPassword.length() < 8) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Administrator space is not enabled");
        if (System.currentTimeMillis() < lockedUntil) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts, wait a minute");
        boolean ok = r != null && r.password() != null && (adminEmail.isEmpty() || (r.email() != null && r.email().strip().equalsIgnoreCase(adminEmail))) && MessageDigest.isEqual(r.password().getBytes(StandardCharsets.UTF_8), adminPassword.getBytes(StandardCharsets.UTF_8));
        if (!ok) {
            if (++fails >= MAX_FAILS) { lockedUntil = System.currentTimeMillis() + LOCK_MS; fails = 0; }
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong password");
        }
        fails = 0;
        return Map.of("token", tokens.issue("ADMIN", "ADMIN", "Administration", ""), "role", "ADMIN", "code", "ADMIN", "name", "Administration");
    }

    @GetMapping("/api/v1/admin/requests")
    public List<RequestView> list() {
        return requests.findAllByOrderByCreatedAtDesc().stream().map(AdminController::view).toList();
    }

    /** Creates the institution account. The first password is returned ONCE here (and sent by e-mail if a mail sender is set). */
    @PostMapping("/api/v1/admin/requests/{id}/approve")
    @Transactional
    public Map<String, Object> approve(@PathVariable Long id) {
        AccountRequest r = pending(id);
        if (places.findByKindAndNameIgnoreCase(r.getKind(), r.getInstitutionName()).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This institution already has an account");
        double[] xy = TunisianCities.find(r.getCity()).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "unknown city"));
        String prefix = r.getKind() == Place.Kind.HOSPITAL ? "H-" : "B-";
        int n = 2001;
        while (places.findByKindAndCodeIgnoreCase(r.getKind(), prefix + n).isPresent()) n++;
        String code = prefix + n;
        boolean chosen = r.getPasswordHash() != null;
        String password = chosen ? null : hasher.temporary();
        Place created = new Place(r.getKind(), code, r.getInstitutionName(), r.getCity(), xy[0], xy[1], r.getEmail());
        created.assignWorkCode(workCodes.newInstitutionCode());
        places.save(created);
        credentials.save(new Credential(r.getKind().name(), code, chosen ? r.getPasswordHash() : hasher.hash(password)));
        r.approve(code);
        requests.save(r);
        mail.send(r.getEmail(), "BloodLink : votre compte est validé", chosen
                ? "Votre compte est validé. Code : " + code + "\nConnectez-vous avec votre e-mail et le mot de passe choisi lors de la demande."
                : "Code : " + code + "\nMot de passe provisoire : " + password + "\nChangez-le après la première connexion.");
        java.util.Map<String, Object> out = new java.util.HashMap<>();
        out.put("code", code); out.put("workCode", created.getWorkCode()); out.put("email", r.getEmail()); out.put("role", r.getKind().name());
        if (!chosen) out.put("initialPassword", password);
        return out;
    }

    @GetMapping("/api/v1/admin/staff")
    public List<StaffAdminView> staffList() {
        return staffRepo.findAllByOrderByCreatedAtDesc().stream().map(s -> new StaffAdminView(s.getCode(), s.getFullName(), s.getEmail(), s.getRole(), s.getPlaceCode(),
                places.findByKindAndCodeIgnoreCase(Place.Kind.valueOf(s.getRole()), s.getPlaceCode()).map(Place::getName).orElse(""), s.getStatus(), s.getCreatedAt())).toList();
    }

    @PostMapping("/api/v1/admin/staff/{code}/approve")
    @Transactional
    public Map<String, String> staffApprove(@PathVariable String code) {
        StaffMember s = staffRepo.findByCodeIgnoreCase(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Staff member not found"));
        s.activate(); staffRepo.save(s);
        return Map.of("status", "ACTIVE");
    }

    @DeleteMapping("/api/v1/admin/staff/{code}")
    @Transactional
    public Map<String, String> staffRemove(@PathVariable String code) {
        StaffMember s = staffRepo.findByCodeIgnoreCase(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Staff member not found"));
        credentials.findByRoleAndCodeIgnoreCase(s.getRole(), s.getCode()).ifPresent(credentials::delete);
        staffRepo.delete(s);
        return Map.of("status", "Access removed");
    }

    @PostMapping("/api/v1/admin/requests/{id}/reject")
    @Transactional
    public RequestView reject(@PathVariable Long id, @RequestBody(required = false) Decision d) {
        AccountRequest r = pending(id);
        String note = d == null || d.note() == null ? null : d.note().strip();
        if (note != null && note.length() > 300) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "note is too long (300 characters at most)");
        r.reject(note == null || note.isEmpty() ? null : note);
        return view(requests.save(r));
    }

    private AccountRequest pending(Long id) {
        AccountRequest r = requests.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
        if (r.getStatus() != AccountRequest.Status.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT, "Request already decided");
        return r;
    }

    private static RequestView view(AccountRequest r) {
        return new RequestView(r.getId(), r.getKind().name(), r.getInstitutionName(), r.getCity(), r.getContactName(), r.getEmail(),
                r.getProofNumber(), r.getStatus().name(), r.getNote(), r.getPlaceCode(), r.getCreatedAt(), r.getDecidedAt());
    }
}
