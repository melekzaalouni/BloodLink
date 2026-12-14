package tn.bloodlink.donor.access;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Object-level checks using the donor profile linked to the verified account code. */
@Component
public class DonorAuthorization {
    private final DonorProfileRepository profiles;

    public DonorAuthorization(DonorProfileRepository profiles) {
        this.profiles = profiles;
    }

    public void requireOwner(AccessToken.Claims who, Long donorId) {
        requireLogin(who);
        if (!"DONOR".equals(who.role()) || profiles.findByCodeIgnoreCase(who.code())
                .map(DonorProfile::getDonorId).filter(donorId::equals).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This is not your donor record");
        }
    }

    public void requireOwnerOrAdmin(AccessToken.Claims who, Long donorId) {
        requireLogin(who);
        if (!"ADMIN".equals(who.role())) requireOwner(who, donorId);
    }

    public void requireAdmin(AccessToken.Claims who) {
        requireLogin(who);
        if (!"ADMIN".equals(who.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
    }

    private static void requireLogin(AccessToken.Claims who) {
        if (who == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
    }
}
