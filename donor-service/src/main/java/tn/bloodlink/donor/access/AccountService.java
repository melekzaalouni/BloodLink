package tn.bloodlink.donor.access;

import java.util.Optional;

import org.springframework.stereotype.Service;

import tn.bloodlink.donor.domain.Donor;

/** Finds an account by role + code and checks its e-mail. */
@Service
public class AccountService {
    public record Identity(String role, String code, String name, String email, String city) { }

    private final PlaceRepository places;
    private final DonorProfileRepository profiles;
    private final DonorLookupRepository donors;

    private final StaffMemberRepository staff;
    private final AccountRequestRepository requests;
    private final CredentialRepository credentials;

    public AccountService(PlaceRepository places, DonorProfileRepository profiles, DonorLookupRepository donors, StaffMemberRepository staff, AccountRequestRepository requests, CredentialRepository credentials) {
        this.places = places; this.profiles = profiles; this.donors = donors; this.staff = staff; this.requests = requests; this.credentials = credentials;
    }

    public boolean isSessionActive(AccessToken.Claims who) {
        if ("ADMIN".equals(who.role())) return true;
        return credentials.findByRoleAndCodeIgnoreCase(who.role(), who.code())
                .filter(c -> c.getSessionVersion().equals(who.sessionVersion()))
                .isPresent() && !isPendingStaff(who.role(), who.code());
    }

    /** True when this e-mail already belongs to an institution, a staff member (active or pending) or a waiting request. */
    public boolean emailTaken(String email) {
        return places.existsByContactEmailIgnoreCase(email) || staff.existsByEmailIgnoreCase(email)
                || requests.existsByEmailIgnoreCaseAndStatus(email, AccountRequest.Status.PENDING);
    }

    /** Login without a code: the e-mail alone designates the account. Empty if none or ambiguous. Works for donors (v6: no more personal code field), hospitals and banks. */
    public Optional<Identity> byEmail(String role, String email) {
        if ("DONOR".equals(role)) {
            return donors.findByEmailIgnoreCase(email).flatMap(d -> profiles.findByDonorId(d.getId())
                    .map(p -> new Identity(role, p.getCode(), d.getFullName(), d.getEmail(), p.getCity())));
        }
        if (!"HOSPITAL".equals(role) && !"BANK".equals(role)) return Optional.empty();
        java.util.List<Place> ps = places.findByKindAndContactEmailIgnoreCase(Place.Kind.valueOf(role), email);
        if (ps.size() == 1) return find(role, ps.get(0).getCode());
        if (!ps.isEmpty()) return Optional.empty();
        java.util.List<StaffMember> ss = staff.findByRoleAndEmailIgnoreCase(role, email);
        return ss.size() == 1 ? find(role, ss.get(0).getCode()) : Optional.empty();
    }

    /** CIN of the person behind this account, or null (institution accounts, accounts created before the CIN existed). */
    public String cinOf(String role, String code) {
        if ("DONOR".equals(role)) return profiles.findByCodeIgnoreCase(code).flatMap(p -> donors.findById(p.getDonorId())).map(Donor::getCin).orElse(null);
        return staff.findByRoleAndCodeIgnoreCase(role, code).map(StaffMember::getCin).orElse(null);
    }

    public boolean isPendingStaff(String role, String code) {
        return staff.findByRoleAndCodeIgnoreCase(role, code).map(s -> !s.isActive()).orElse(false);
    }

    /** Empty when the code does not exist or the e-mail does not match. */
    public Optional<Identity> identity(String role, String code, String email) {
        return find(role, code).filter(i -> i.email().equalsIgnoreCase(email));
    }

    public Optional<Identity> find(String role, String code) {
        switch (role) {
            case "DONOR": {
                Optional<DonorProfile> p = profiles.findByCodeIgnoreCase(code);
                return p.flatMap(x -> donors.findById(x.getDonorId()).map((Donor d) ->
                        new Identity(role, x.getCode(), d.getFullName(), d.getEmail(), x.getCity())));
            }
            case "HOSPITAL":
            case "BANK":
            {
                Optional<Identity> inst = places.findByKindAndCodeIgnoreCase(Place.Kind.valueOf(role), code)
                        .map(p -> new Identity(role, p.getCode(), p.getName(), p.getContactEmail(), p.getCity()));
                if (inst.isPresent()) return inst;
                // staff invited by a validated institution: same institution name and city, own e-mail
                return staff.findByRoleAndCodeIgnoreCase(role, code).flatMap(s -> places.findByKindAndCodeIgnoreCase(Place.Kind.valueOf(role), s.getPlaceCode())
                        .map(p -> new Identity(role, s.getCode(), p.getName(), s.getEmail(), p.getCity())));
            }
            default:
                return Optional.empty();
        }
    }
}
