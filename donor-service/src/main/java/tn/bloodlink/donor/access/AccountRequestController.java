package tn.bloodlink.donor.access;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** PUBLIC form: a hospital or blood bank asks for an account. Creates a PENDING request only: no account, no access, no data. */
@RestController
@RequestMapping("/api/v1/access/requests")
public class AccountRequestController {
    public record RequestForm(String kind, String institutionName, String city, String contactName, String email, String proofNumber, String password) { }
    private static final int MAX_PENDING = 200;
    private final AccountRequestRepository requests;
    private final PlaceRepository places;

    private final AccountService accounts;
    private final PasswordHasher hasher;

    public AccountRequestController(AccountRequestRepository requests, PlaceRepository places, AccountService accounts, PasswordHasher hasher) {
        this.requests = requests; this.places = places; this.accounts = accounts; this.hasher = hasher;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> submit(@RequestBody RequestForm f) {
        if (f == null) throw bad("form is required");
        Place.Kind kind;
        try { kind = Place.Kind.valueOf(String.valueOf(f.kind()).toUpperCase()); } catch (IllegalArgumentException e) { throw bad("kind must be HOSPITAL or BANK"); }
        String inst = clean(f.institutionName()), contact = clean(f.contactName()), email = clean(f.email()), proof = clean(f.proofNumber());
        if (inst.length() < 3 || inst.length() > 120) throw bad("institutionName is required (3 to 120 characters)");
        if (contact.length() < 3 || contact.length() > 120) throw bad("contactName is required (3 to 120 characters)");
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") || email.length() > 150) throw bad("email is not valid");
        if (proof.length() < 3 || proof.length() > 60) throw bad("proofNumber is required (3 to 60 characters)");
        if (f.city() == null || TunisianCities.find(f.city()).isEmpty()) throw bad("unknown city");
        if (places.findByKindAndNameIgnoreCase(kind, inst).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "This institution already has an account");
        String pw = f.password() == null ? "" : f.password();
        if (pw.length() < 8 || pw.length() > 72) throw bad("password must have 8 to 72 characters");
        if (accounts.emailTaken(email)) throw new ResponseStatusException(HttpStatus.CONFLICT, "This e-mail already has an account or a waiting request");
        if (requests.countByStatus(AccountRequest.Status.PENDING) >= MAX_PENDING) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many pending requests");
        AccountRequest r = requests.save(new AccountRequest(kind, inst, f.city(), contact, email, proof, hasher.hash(pw)));
        return Map.of("id", r.getId(), "status", r.getStatus().name());
    }

    private static String clean(String s) { return s == null ? "" : s.strip(); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
