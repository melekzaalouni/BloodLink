package tn.bloodlink.donor.access;

import java.time.LocalDate;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import tn.bloodlink.donor.domain.AppointmentStatus;

/**
 * Taken appointment slots of one blood bank, for the booking calendar (DONOR only, see AccessFilter).
 * Returns the time and whether it is the caller's own appointment. No other user's identity is returned.
 * Read only: booking still uses the existing POST /api/v1/donors/{id}/appointments.
 */
@RestController
@RequestMapping("/api/v1/slots")
public class SlotController {
    public record Taken(java.time.LocalDateTime at, boolean mine) { }

    private final AppointmentLookupRepository appointments;
    private final DonorProfileRepository profiles;
    private final DonorRegionPolicy donorRegions;
    private final PlaceRepository places;

    public SlotController(AppointmentLookupRepository appointments, DonorProfileRepository profiles, DonorRegionPolicy donorRegions, PlaceRepository places) {
        this.appointments = appointments; this.profiles = profiles; this.donorRegions = donorRegions; this.places = places;
    }

    @GetMapping
    public List<Taken> taken(@RequestAttribute("access.claims") AccessToken.Claims who, @RequestParam String bank,
            @RequestParam(required = false) LocalDate from, @RequestParam(defaultValue = "14") int days) {
        // Same region rule as the bank lists: a donor cannot probe the slots of a bank outside their regions.
        java.util.Set<String> ok = donorRegions.allowedRegions(who.code());
        if (!ok.isEmpty()) {
            String city = places.findByKindAndNameIgnoreCase(Place.Kind.BANK, bank).map(Place::getCity).orElse(null);
            if (city != null && !ok.contains(city.toLowerCase()))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This blood bank is outside your regions");
        }
        LocalDate start = from != null ? from : LocalDate.now();
        Long me = profiles.findByCodeIgnoreCase(who.code()).map(DonorProfile::getDonorId).orElse(-1L);
        return appointments.findByBankNameAndStatusAndScheduledAtBetween(bank, AppointmentStatus.BOOKED,
                start.atStartOfDay(), start.plusDays(Math.min(Math.max(days, 1), 60)).atStartOfDay())
                .stream().map(a -> new Taken(a.getScheduledAt(), me.equals(a.getDonorId()))).toList();
    }
}
