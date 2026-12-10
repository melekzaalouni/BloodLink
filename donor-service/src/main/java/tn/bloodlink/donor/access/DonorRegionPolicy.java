package tn.bloodlink.donor.access;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

/**
 * Which blood banks a donor may see: the banks of the donor's own region, plus the two nearest other regions that have at least one blood bank
 * (distance between the main cities of the governorates). A donor never sees the other banks of the country.
 */
@Component
public class DonorRegionPolicy {
    public static final int NEAREST = 2;

    private final PlaceRepository places;
    private final DonorProfileRepository profiles;

    public DonorRegionPolicy(PlaceRepository places, DonorProfileRepository profiles) {
        this.places = places; this.profiles = profiles;
    }

    /** Regions (governorate names, lower case) whose banks this donor can see. Empty when the donor's region is unknown. */
    public Set<String> allowedRegions(String donorCode) {
        return allowed(profiles.findByCodeIgnoreCase(donorCode).map(DonorProfile::getCity).orElse(null));
    }

    /** Same rule from the donor id (used when booking an appointment). Empty when the donor's region is unknown. */
    public Set<String> allowedRegionsByDonorId(Long donorId) {
        return allowed(donorId == null ? null : profiles.findByDonorId(donorId).map(DonorProfile::getCity).orElse(null));
    }

    private Set<String> allowed(String own) {
        Set<String> out = new LinkedHashSet<>();
        if (own == null) return out;
        out.add(own.toLowerCase());
        double[] xy = TunisianCities.find(own).orElse(null);
        if (xy == null) return out;
        Set<String> withBank = new LinkedHashSet<>();
        for (Place p : places.findByKindOrderByName(Place.Kind.BANK)) withBank.add(p.getCity());
        List<String> near = new ArrayList<>(withBank);
        near.removeIf(c -> c.equalsIgnoreCase(own) || TunisianCities.find(c).isEmpty());
        near.sort(Comparator.comparingDouble(c -> { double[] o = TunisianCities.find(c).get(); return TunisianCities.km(xy[0], xy[1], o[0], o[1]); }));
        near.stream().limit(NEAREST).forEach(c -> out.add(c.toLowerCase()));
        return out;
    }

    public boolean sees(String donorCode, String bankCity) {
        return bankCity != null && allowedRegions(donorCode).contains(bankCity.toLowerCase());
    }

    /** True when the rule cannot decide (donor without a known region): those accounts keep the old behaviour. */
    public boolean unknownRegion(String donorCode) {
        return allowedRegions(donorCode).isEmpty();
    }
}
