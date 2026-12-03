package tn.bloodlink.donor.access;

import java.util.List;
import java.util.Optional;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tn.bloodlink.donor.domain.Donor;

/** Read-only lists for hospitals and blood banks (role check in AccessFilter). No POST/PUT/DELETE here. */
@RestController
@RequestMapping("/api/v1/directory")
public class DirectoryController {
    public record DonorView(String fullName, String bloodType, String city, java.time.LocalDate lastDonation, String cin) { }
    public record PlaceView(String code, String name, String city) { }

    private final DonorLookupRepository donors;
    private final DonorProfileRepository profiles;
    private final PlaceRepository places;

    private final AccountService accounts;
    private final DonorRegionPolicy donorRegions;

    public DirectoryController(DonorLookupRepository donors, DonorProfileRepository profiles, PlaceRepository places, AccountService accounts, DonorRegionPolicy donorRegions) {
        this.donorRegions = donorRegions; this.donors = donors; this.profiles = profiles; this.places = places; this.accounts = accounts;
    }

    /** No e-mail or phone is returned. */
    /** A hospital or a blood bank sees only the donors of its own city/region. */
    @GetMapping("/donors")
    public List<DonorView> donors(@RequestAttribute("access.claims") AccessToken.Claims who) {
        String region = regionOf(who);
        return donors.findAll().stream().map((Donor d) -> new DonorView(d.getFullName(), d.getBloodType(),
                profiles.findByDonorId(d.getId()).map(DonorProfile::getCity).orElse(null), d.getLastDonation(), d.getCin()))
                .filter(v -> region == null || region.equalsIgnoreCase(v.city())).toList();
    }

    /** Hospitals of the region given by ?region= (a governorate); without it, the user's own region. */
    @GetMapping("/hospitals")
    public List<PlaceView> hospitals(@RequestAttribute("access.claims") AccessToken.Claims who, @RequestParam(required = false) String region) { return view(Place.Kind.HOSPITAL, region != null && !region.isBlank() ? region : regionOf(who)); }

    /** Hospital and bank users see all the blood banks of their own region; a donor (no region here) sees all the blood banks of Tunisia. */
    @GetMapping("/banks")
    public List<PlaceView> banks(@RequestAttribute("access.claims") AccessToken.Claims who, @RequestParam(required = false) String region) {
        // a donor only sees the banks of their own region and of the two nearest regions (the region parameter is ignored for donors)
        if ("DONOR".equals(who.role())) return view(Place.Kind.BANK, null).stream().filter(v -> donorRegions.sees(who.code(), v.city())).toList();
        return view(Place.Kind.BANK, region != null && !region.isBlank() ? region : regionOf(who)); }

    private String regionOf(AccessToken.Claims who) {
        Place.Kind k = "HOSPITAL".equals(who.role()) ? Place.Kind.HOSPITAL : "BANK".equals(who.role()) ? Place.Kind.BANK : null;
        if (k == null) return null;
        Optional<Place> p = places.findByKindAndCodeIgnoreCase(k, who.code());
        if (p.isPresent()) return p.get().getCity();
        return accounts.find(who.role(), who.code()).map(AccountService.Identity::city).orElse(""); // staff: city of their institution
    }

    private List<PlaceView> view(Place.Kind k, String region) {
        return places.findByKindOrderByName(k).stream().filter(p -> region == null || region.equalsIgnoreCase(p.getCity()))
                .map(p -> new PlaceView(p.getCode(), p.getName(), p.getCity())).toList();
    }
}
