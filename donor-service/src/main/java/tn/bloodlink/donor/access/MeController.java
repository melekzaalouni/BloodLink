package tn.bloodlink.donor.access;

import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import tn.bloodlink.donor.domain.Donor;

/**
 * The logged-in user reads and edits their own details (any role).
 * Donor: name, e-mail, phone, city. Hospital and bank: e-mail and city (the name comes from the register).
 * Nothing here can delete or create anyone.
 */
@RestController
@RequestMapping("/api/v1/access/me")
public class MeController {
    public record Me(String role, String code, String name, String email, String phone, String city, Long donorId, String workCode, String cin) { }
    public record MeUpdate(String name, String email, String phone, String city, String cin, String currentPassword) { }

    private final AccountService accounts;
    private final DonorProfileRepository profiles;
    private final DonorLookupRepository donors;
    private final PlaceRepository places;
    private final StaffMemberRepository staffRepo;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final AuthRateLimits limits;

    public MeController(AccountService accounts, DonorProfileRepository profiles, DonorLookupRepository donors, PlaceRepository places, StaffMemberRepository staffRepo,
            CredentialRepository credentials, PasswordHasher hasher, AuthRateLimits limits) {
        this.credentials = credentials; this.hasher = hasher; this.limits = limits;
        this.staffRepo = staffRepo; this.accounts = accounts; this.profiles = profiles; this.donors = donors; this.places = places;
    }

    @GetMapping
    public Me get(@RequestAttribute("access.claims") AccessToken.Claims who) {
        AccountService.Identity i = accounts.find(who.role(), who.code()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        String phone = "";
        Long donorId = null;
        if ("DONOR".equals(who.role())) {
            donorId = profiles.findByCodeIgnoreCase(who.code()).map(DonorProfile::getDonorId).orElse(null);
            phone = profiles.findByCodeIgnoreCase(who.code()).flatMap(p -> donors.findById(p.getDonorId())).map(Donor::getPhone).orElse("");
        }
        return new Me(i.role(), i.code(), i.name(), i.email(), phone == null ? "" : phone, i.city(), donorId, workCodeOf(who), accounts.cinOf(who.role(), who.code()));
    }

    /** Only the institution account itself (not its staff) sees the work code, to hand it to its doctors or managers. */
    private String workCodeOf(AccessToken.Claims who) {
        if (!"HOSPITAL".equals(who.role()) && !"BANK".equals(who.role())) return null;
        return places.findByKindAndCodeIgnoreCase(Place.Kind.valueOf(who.role()), who.code()).map(Place::getWorkCode).orElse(null);
    }

    @PutMapping
    @Transactional
    public Me update(@RequestAttribute("access.claims") AccessToken.Claims who, @RequestBody MeUpdate u) {
        if (u == null || u.email() == null || u.email().length() > 254 || !u.email().strip().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "email is not valid");
        if (!"DONOR".equals(who.role()) && places.findByKindAndCodeIgnoreCase(Place.Kind.valueOf(who.role()), who.code()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the institution account can change these details");
        }
        String email = u.email().strip().toLowerCase(Locale.ROOT);
        AccountService.Identity current = accounts.find(who.role(), who.code())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        if (!current.email().equalsIgnoreCase(email)) {
            limits.require("email-change", who.role() + ":" + who.code(), 8, 60_000);
            Credential credential = credentials.findLockedByRoleAndCodeIgnoreCase(who.role(), who.code())
                    .filter(c -> c.getSessionVersion().equals(who.sessionVersion()) && u.currentPassword() != null
                            && u.currentPassword().length() <= 256 && hasher.matches(u.currentPassword(), c.getPasswordHash()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Current password required to change e-mail"));
            if (accounts.emailTaken(email)) throw new ResponseStatusException(HttpStatus.CONFLICT, "E-mail already used");
            credential.clearReset();
        }
        double[] xy = u.city() == null ? null : TunisianCities.find(u.city()).orElse(null);
        if (xy == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unknown city");
        if ("DONOR".equals(who.role())) {
            DonorProfile p = profiles.findByCodeIgnoreCase(who.code()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"));
            Donor d = donors.findById(p.getDonorId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Donor not found"));
            if (u.name() == null || u.name().isBlank() || u.name().length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name is required (100 characters at most)");
            if (u.phone() != null && !u.phone().isBlank() && !u.phone().matches("^\\+?[0-9]{8,15}$")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "phone must contain 8 to 15 digits, optional leading +");
            donors.findByEmailIgnoreCase(email).filter(o -> !o.getId().equals(d.getId())).ifPresent(o -> { throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already used"); });
            // an old donor without CIN can add it here (8 digits, unique); an existing CIN is never replaced
            if (u.cin() != null && !u.cin().isBlank() && d.getCin() == null) {
                String c = u.cin().strip();
                if (!c.matches("^[0-9]{8}$")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cin must be exactly 8 digits");
                if (donors.existsByCin(c) || staffRepo.existsByCin(c)) throw new ResponseStatusException(HttpStatus.CONFLICT, "This CIN already has an account");
                d.setCin(c);
            }
            d.setFullName(u.name().trim()); d.setEmail(email); d.setPhone(u.phone() == null || u.phone().isBlank() ? null : u.phone());
            donors.save(d);
            p.moveTo(u.city(), xy[0], xy[1]);
            profiles.save(p);
        } else {
            Place pl = places.findByKindAndCodeIgnoreCase(Place.Kind.valueOf(who.role()), who.code()).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the institution account can change these details"));
            pl.update(email, u.city(), xy[0], xy[1]);
            places.save(pl);
        }
        return get(who);
    }
}
