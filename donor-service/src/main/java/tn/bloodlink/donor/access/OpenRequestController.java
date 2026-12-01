package tn.bloodlink.donor.access;

import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import tn.bloodlink.donor.repository.BloodRequestRepository;
import tn.bloodlink.donor.domain.Donor;

/**
 * Open blood requests, that the donor's blood type can fill, of hospitals near the logged-in donor (role DONOR, see AccessFilter).
 * A request is "open" while it waits (PENDING or APPROVED): refused or satisfied (delivered by a bank) requests disappear.
 * The hospital is found by BloodRequest.hospitalName = Place.name.
 * Reads the existing blood_requests table through the existing BloodRequestRepository (no change to it).
 */
@RestController
@RequestMapping("/api/v1/open-requests")
public class OpenRequestController {
    public record OpenRequest(Long id, String hospitalName, String city, String bloodType, int units, String status, double distanceKm) { }

    private final BloodRequestRepository requests;
    private final PlaceRepository places;
    private final DonorProfileRepository profiles;
    private final DonorLookupRepository donors;

    /** Blood types each donor type can give to (same table as the website's compatibility checker). */
    private static final java.util.Map<String, java.util.Set<String>> GIVES = java.util.Map.of(
            "O-", java.util.Set.of("O-", "O+", "A-", "A+", "B-", "B+", "AB-", "AB+"),
            "O+", java.util.Set.of("O+", "A+", "B+", "AB+"),
            "A-", java.util.Set.of("A-", "A+", "AB-", "AB+"),
            "A+", java.util.Set.of("A+", "AB+"),
            "B-", java.util.Set.of("B-", "B+", "AB-", "AB+"),
            "B+", java.util.Set.of("B+", "AB+"),
            "AB-", java.util.Set.of("AB-", "AB+"),
            "AB+", java.util.Set.of("AB+"));

    public OpenRequestController(BloodRequestRepository requests, PlaceRepository places, DonorProfileRepository profiles, DonorLookupRepository donors) {
        this.requests = requests; this.places = places; this.profiles = profiles; this.donors = donors;
    }

    @GetMapping
    public List<OpenRequest> nearby(@RequestAttribute("access.claims") AccessToken.Claims who,
            @RequestParam(defaultValue = "50") double radiusKm,
            @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lon) {
        DonorProfile me = profiles.findByCodeIgnoreCase(who.code())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"));
        double fromLat = lat != null ? lat : me.getLatitude(), fromLon = lon != null ? lon : me.getLongitude();
        java.util.Set<String> can = donors.findById(me.getDonorId()).map(Donor::getBloodType).map(GIVES::get).orElse(java.util.Set.of());
        return requests.findAll().stream()
                .filter(r -> "PENDING".equals(r.getStatus()) || "APPROVED".equals(r.getStatus()))
                .filter(r -> can.contains(r.getBloodType())) // only requests this donor's blood type can fill
                .map(r -> places.findByKindAndNameIgnoreCase(Place.Kind.HOSPITAL, r.getHospitalName())
                        .map(h -> new OpenRequest(r.getId(), r.getHospitalName(), h.getCity(), r.getBloodType(), r.getUnits(), r.getStatus(),
                                Math.round(TunisianCities.km(fromLat, fromLon, h.getLatitude(), h.getLongitude()) * 10) / 10.0))
                        .orElse(null))
                .filter(o -> o != null && o.distanceKm() <= radiusKm)
                .sorted(Comparator.comparingDouble(OpenRequest::distanceKm))
                .toList();
    }
}
