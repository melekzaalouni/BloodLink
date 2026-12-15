package tn.bloodlink.donor.access;

import tn.bloodlink.donor.integration.ProjectionRecorder;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Per-bank stock (v6). A bank reads and adjusts its own stock (/api/v1/bank-stock, role BANK);
 * a hospital (or a bank) reads the stock of one bank before sending it a request
 * (/api/v1/directory/banks/{code}/stock, same read-only access as the directory).
 */
@RestController
public class BankStockController {
    public record Row(String bloodType, int units, int threshold, boolean urgent) { }
    public record Adjust(Integer delta) { }

    private static final List<String> ORDER = List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");

    private final PlaceRepository places;
    private final StaffMemberRepository staff;
    private final BankStockRepository stocks;
    private final ProjectionRecorder projections;
    private final BankStockSeeder seeder;

    public BankStockController(PlaceRepository places, StaffMemberRepository staff, BankStockRepository stocks, BankStockSeeder seeder, ProjectionRecorder projections) {
        this.projections = projections;
        this.places = places; this.staff = staff; this.stocks = stocks; this.seeder = seeder;
    }

    private Place institution(AccessToken.Claims who, Place.Kind kind) {
        return places.findByKindAndCodeIgnoreCase(kind, who.code())
                .or(() -> staff.findByRoleAndCodeIgnoreCase(kind.name(), who.code())
                        .flatMap(s -> places.findByKindAndCodeIgnoreCase(kind, s.getPlaceCode())))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Only a " + kind + " account can use this route"));
    }

    private List<Row> rows(String bankCode) {
        seeder.ensureRows(bankCode);
        return stocks.findByPlaceCodeIgnoreCase(bankCode).stream()
                .sorted(Comparator.comparingInt(s -> ORDER.indexOf(s.getBloodType()) < 0 ? 99 : ORDER.indexOf(s.getBloodType())))
                .map(s -> new Row(s.getBloodType(), s.getUnits(), s.getThreshold(), s.isUrgent())).toList();
    }

    /** The bank's own stock (8 rows, one per blood type). */
    @GetMapping("/api/v1/bank-stock")
    public List<Row> own(@RequestAttribute("access.claims") AccessToken.Claims who) {
        return rows(institution(who, Place.Kind.BANK).getCode());
    }

    /** Adjusts one blood type: delta positive = units in, negative = units out. */
    @PostMapping("/api/v1/bank-stock/{bloodType}")
    @Transactional
    public ResponseEntity<?> adjust(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable String bloodType,
            @RequestBody Adjust a) {
        Place bank = institution(who, Place.Kind.BANK);
        String bt = bloodType == null ? "" : bloodType.strip().toUpperCase();
        if (!ORDER.contains(bt)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bloodType must be one of the 8 blood types");
        if (a == null || a.delta() == null || a.delta() == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "delta is required");
        seeder.ensureRows(bank.getCode());
        BankStock s = stocks.findLockedByPlaceCodeIgnoreCaseAndBloodType(bank.getCode(), bt).orElseThrow();
        if ((long) s.getUnits() + a.delta() > Integer.MAX_VALUE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock is too large");
        if ((long) s.getUnits() + a.delta() < 0)
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "Not enough stock", "bloodType", bt, "available", s.getUnits()));
        s.changeUnits(a.delta());
        projections.stock(stocks.save(s));
        return ResponseEntity.ok(new Row(s.getBloodType(), s.getUnits(), s.getThreshold(), s.isUrgent()));
    }

    /** The stock of one bank, so a hospital knows who to ask. Same read access as the directory. */
    @GetMapping("/api/v1/directory/banks/{code}/stock")
    public List<Row> ofBank(@PathVariable String code) {
        Place bank = places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown blood bank"));
        return rows(bank.getCode());
    }
}
