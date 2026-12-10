package tn.bloodlink.donor.access;

import java.util.Comparator;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Blood banks with their stock, for the DONOR space (v7). The donor sees every bank with the
 * level of each blood type, so he knows who needs him even when no hospital request is open.
 * A type is "urgent" when its units are under the bank's threshold (same rule as the bank screen).
 * Read only: booking still uses POST /api/v1/donors/{id}/appointments.
 */
@RestController
@RequestMapping("/api/v1/donor-banks")
public class DonorBankController {
    public record StockRow(String bloodType, int units, int threshold, boolean urgent) { }
    public record BankNeed(String code, String name, String city, double latitude, double longitude, List<StockRow> stock) { }

    private static final List<String> ORDER = List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");

    private final PlaceRepository places;
    private final BankStockRepository stocks;
    private final BankStockSeeder seeder;
    private final DonorRegionPolicy regions;

    public DonorBankController(PlaceRepository places, BankStockRepository stocks, BankStockSeeder seeder, DonorRegionPolicy regions) {
        this.places = places; this.stocks = stocks; this.seeder = seeder; this.regions = regions;
    }

    @GetMapping
    public List<BankNeed> banks(@RequestAttribute("access.claims") AccessToken.Claims who) {
        java.util.Set<String> ok = regions.allowedRegions(who.code());
        return places.findByKindOrderByName(Place.Kind.BANK).stream().filter(b -> b.getCity() != null && ok.contains(b.getCity().toLowerCase())).map(b -> {
            seeder.ensureRows(b.getCode());
            List<StockRow> rows = stocks.findByPlaceCodeIgnoreCase(b.getCode()).stream()
                    .sorted(Comparator.comparingInt(s -> ORDER.indexOf(s.getBloodType()) < 0 ? 99 : ORDER.indexOf(s.getBloodType())))
                    .map(s -> new StockRow(s.getBloodType(), s.getUnits(), s.getThreshold(), s.isUrgent())).toList();
            return new BankNeed(b.getCode(), b.getName(), b.getCity(), b.getLatitude(), b.getLongitude(), rows);
        }).toList();
    }
}
