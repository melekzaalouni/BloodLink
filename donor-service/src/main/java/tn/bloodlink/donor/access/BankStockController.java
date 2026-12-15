package tn.bloodlink.donor.access;

import tn.bloodlink.donor.stock.BankInventory;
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

    private final PlaceRepository places;
    private final InstitutionAccess institutions;
    private final BankInventory inventory;

    public BankStockController(PlaceRepository places, InstitutionAccess institutions, BankInventory inventory) {
        this.places = places;
        this.institutions = institutions;
        this.inventory = inventory;
    }

    private List<Row> rows(String bankCode) {
        return inventory.levels(bankCode).stream().map(BankStockController::view).toList();
    }

    private static Row view(BankInventory.Row row) { return new Row(row.bloodType(), row.units(), row.threshold(), row.urgent()); }

    /** The bank's own stock (8 rows, one per blood type). */
    @GetMapping("/api/v1/bank-stock")
    public List<Row> own(@RequestAttribute("access.claims") AccessToken.Claims who) {
        return rows(institutions.require(who, Place.Kind.BANK).getCode());
    }

    /** Adjusts one blood type: delta positive = units in, negative = units out. */
    @PostMapping("/api/v1/bank-stock/{bloodType}")
    @Transactional
    public ResponseEntity<?> adjust(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable String bloodType,
            @RequestBody Adjust a) {
        Place bank = institutions.require(who, Place.Kind.BANK);
        String bt = BankInventory.normalizeType(bloodType);
        if (!BankInventory.knownType(bt)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bloodType must be one of the 8 blood types");
        if (a == null || a.delta() == null || a.delta() == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "delta is required");
        BankInventory.Adjustment change = inventory.adjust(bank.getCode(), bt, a.delta());
        if (!change.applied()) return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", "Not enough stock", "bloodType", bt, "available", change.available()));
        return ResponseEntity.ok(view(change.row()));
    }

    /** The stock of one bank, so a hospital knows who to ask. Same read access as the directory. */
    @GetMapping("/api/v1/directory/banks/{code}/stock")
    public List<Row> ofBank(@PathVariable String code) {
        Place bank = places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown blood bank"));
        return rows(bank.getCode());
    }
}
