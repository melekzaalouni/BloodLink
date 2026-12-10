package tn.bloodlink.donor.access;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * The manager of a validated hospital or blood bank invites its doctors / staff. Only the institution account (the one in the places table)
 * can do it; a staff member cannot invite anyone. Staff log in with the same role as the institution and their own code.
 */
@RestController
@RequestMapping("/api/v1/staff")
public class StaffController {
    public record Invite(String name, String email) { }
    public record StaffView(String code, String name, String email, String status) { }
    private static final int MAX_STAFF = 50;
    private final PlaceRepository places;
    private final StaffMemberRepository staff;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final MailPort mail;
    private final AccountService accounts;

    public StaffController(PlaceRepository places, StaffMemberRepository staff, CredentialRepository credentials, PasswordHasher hasher, MailPort mail, AccountService accounts) {
        this.accounts = accounts; this.places = places; this.staff = staff; this.credentials = credentials; this.hasher = hasher; this.mail = mail;
    }

    @GetMapping
    public List<StaffView> list(@RequestAttribute("access.claims") AccessToken.Claims who) {
        Place p = manager(who);
        return staff.findByRoleAndPlaceCodeIgnoreCaseOrderByFullName(who.role(), p.getCode()).stream().map(s -> new StaffView(s.getCode(), s.getFullName(), s.getEmail(), s.getStatus())).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, String> invite(@RequestAttribute("access.claims") AccessToken.Claims who, @RequestBody Invite r) {
        Place p = manager(who);
        String name = r == null || r.name() == null ? "" : r.name().strip(), email = r == null || r.email() == null ? "" : r.email().strip();
        if (name.length() < 3 || name.length() > 120) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name is required (3 to 120 characters)");
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") || email.length() > 150) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "email is not valid");
        List<StaffMember> current = staff.findByRoleAndPlaceCodeIgnoreCaseOrderByFullName(who.role(), p.getCode());
        if (current.size() >= MAX_STAFF) throw new ResponseStatusException(HttpStatus.CONFLICT, "Staff limit reached");
        if (accounts.emailTaken(email))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This e-mail already has access");
        int n = 1;
        while (staff.existsByCodeIgnoreCase(p.getCode() + "-S" + n)) n++;
        String code = p.getCode() + "-S" + n;
        String password = hasher.temporary();
        staff.save(new StaffMember(who.role(), p.getCode(), code, name, email));
        credentials.save(new Credential(who.role(), code, hasher.hash(password)));
        mail.send(email, "BloodLink : votre accès pour " + p.getName(), "Code : " + code + "\nMot de passe provisoire : " + password + "\nChangez-le après la première connexion.");
        return Map.of("code", code, "initialPassword", password, "name", name, "email", email);
    }

    /** The institution account validates a doctor / staff member who signed up for it. */
    @PostMapping("/{code}/approve")
    @Transactional
    public Map<String, String> approve(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable String code) {
        Place p = manager(who);
        StaffMember s = staff.findByRoleAndCodeIgnoreCase(who.role(), code)
                .filter(x -> x.getPlaceCode().equalsIgnoreCase(p.getCode())).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Staff member not found"));
        s.activate(); staff.save(s);
        return Map.of("status", "ACTIVE");
    }

    @DeleteMapping("/{code}")
    @Transactional
    public Map<String, String> revoke(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable String code) {
        Place p = manager(who);
        StaffMember s = staff.findByRoleAndCodeIgnoreCase(who.role(), code)
                .filter(x -> x.getPlaceCode().equalsIgnoreCase(p.getCode())).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Staff member not found"));
        credentials.findByRoleAndCodeIgnoreCase(who.role(), s.getCode()).ifPresent(credentials::delete);
        staff.delete(s);
        return Map.of("status", "Access removed");
    }

    private Place manager(AccessToken.Claims who) {
        return places.findByKindAndCodeIgnoreCase(Place.Kind.valueOf(who.role()), who.code())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the institution account can manage the team"));
    }
}
