package tn.bloodlink.donor.stock;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.bloodlink.donor.access.BankStock;
import tn.bloodlink.donor.access.BankStockRepository;
import tn.bloodlink.donor.access.BankStockSeeder;
import tn.bloodlink.donor.integration.ProjectionRecorder;

/** Stock rules used by requests, appointments and all inventory views. */
@Service
public class BankInventory {
    public record Row(String bloodType, int units, int threshold, boolean urgent) { }
    public record Adjustment(Row row, int available) {
        public boolean applied() { return row != null; }
    }
    private static final List<String> ORDER = List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    private final BankStockRepository stocks;
    private final BankStockSeeder seeder;
    private final ProjectionRecorder projections;

    public BankInventory(BankStockRepository stocks, BankStockSeeder seeder, ProjectionRecorder projections) {
        this.stocks = stocks;
        this.seeder = seeder;
        this.projections = projections;
    }

    @Transactional
    public List<Row> levels(String bankCode) {
        seeder.ensureRows(bankCode);
        return stocks.findByPlaceCodeIgnoreCase(bankCode).stream()
                .sorted(Comparator.comparingInt(s -> ORDER.contains(s.getBloodType()) ? ORDER.indexOf(s.getBloodType()) : ORDER.size()))
                .map(BankInventory::view).toList();
    }

    @Transactional
    public Optional<Row> level(String bankCode, String bloodType) {
        seeder.ensureRows(bankCode);
        return stocks.findByPlaceCodeIgnoreCaseAndBloodType(bankCode, bloodType).map(BankInventory::view);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Adjustment adjust(String bankCode, String bloodType, int delta) {
        seeder.ensureRows(bankCode);
        BankStock row = stocks.findLockedByPlaceCodeIgnoreCaseAndBloodType(bankCode, bloodType).orElse(null);
        if (row == null) return new Adjustment(null, 0);
        long next = (long) row.getUnits() + delta;
        if (next < 0) return new Adjustment(null, row.getUnits());
        if (next > Integer.MAX_VALUE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock is too large");
        row.changeUnits(delta);
        projections.stock(stocks.save(row));
        return new Adjustment(view(row), row.getUnits());
    }

    public static String normalizeType(String input) { return input == null ? "" : input.strip().toUpperCase(Locale.ROOT); }
    public static boolean knownType(String type) { return ORDER.contains(type); }
    private static Row view(BankStock row) { return new Row(row.getBloodType(), row.getUnits(), row.getThreshold(), row.isUrgent()); }
}
