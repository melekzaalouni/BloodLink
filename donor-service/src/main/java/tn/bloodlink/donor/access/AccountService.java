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

    public AccountService(PlaceRepository places, DonorProfileRepository profiles, DonorLookupRepository donors, StaffMemberRepository staff) {
        this.places = places; this.profiles = profiles; this.donors = donors; this.staff = staff;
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
