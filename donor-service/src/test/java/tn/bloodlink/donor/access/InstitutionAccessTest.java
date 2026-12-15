package tn.bloodlink.donor.access;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InstitutionAccessTest {
    private final PlaceRepository places = mock(PlaceRepository.class);
    private final StaffMemberRepository staff = mock(StaffMemberRepository.class);
    private final InstitutionAccess institutions = new InstitutionAccess(places, staff);
    private final Place bank = new Place(Place.Kind.BANK, "BANK-1", "Fixture Bank", "Tunis", 0, 0, "bank@example.test");

    @Test void institution_account_and_active_staff_resolve_to_the_same_bank() {
        when(places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, "BANK-1")).thenReturn(Optional.of(bank));
        when(staff.findByRoleAndCodeIgnoreCase("BANK", "BANK-1-S1")).thenReturn(Optional.of(
                new StaffMember("BANK", "BANK-1", "BANK-1-S1", "Fixture staff", "staff@example.test", "ACTIVE")));
        assertSame(bank, institutions.require(claims("BANK", "BANK-1"), Place.Kind.BANK));
        assertSame(bank, institutions.require(claims("BANK", "BANK-1-S1"), Place.Kind.BANK));
    }

    @Test void pending_staff_and_other_roles_are_denied() {
        when(staff.findByRoleAndCodeIgnoreCase("BANK", "BANK-1-S2")).thenReturn(Optional.of(
                new StaffMember("BANK", "BANK-1", "BANK-1-S2", "Fixture staff", "pending@example.test", "PENDING")));
        assertDenied(claims("BANK", "BANK-1-S2"));
        assertDenied(claims("HOSPITAL", "BANK-1"));
        verify(places, never()).findByKindAndCodeIgnoreCase(Place.Kind.BANK, "BANK-1");
    }

    private void assertDenied(AccessToken.Claims claims) {
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class, () -> institutions.require(claims, Place.Kind.BANK)).getStatusCode());
    }

    private AccessToken.Claims claims(String role, String code) { return new AccessToken.Claims(role, code, "Test fixture", ""); }
}
