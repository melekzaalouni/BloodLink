package tn.bloodlink.donor.access;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Resolves a verified institution account or its active staff to the institution they represent. */
@Component
public class InstitutionAccess {
    private final PlaceRepository places;
    private final StaffMemberRepository staff;

    public InstitutionAccess(PlaceRepository places, StaffMemberRepository staff) {
        this.places = places;
        this.staff = staff;
    }

    public Place require(AccessToken.Claims who, Place.Kind kind) {
        if (who == null || !kind.name().equals(who.role())) throw denied(kind);
        return places.findByKindAndCodeIgnoreCase(kind, who.code())
                .or(() -> staff.findByRoleAndCodeIgnoreCase(kind.name(), who.code())
                        .filter(StaffMember::isActive)
                        .flatMap(member -> places.findByKindAndCodeIgnoreCase(kind, member.getPlaceCode())))
                .orElseThrow(() -> denied(kind));
    }

    private static ResponseStatusException denied(Place.Kind kind) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Only a " + kind + " account can use this route");
    }
}
