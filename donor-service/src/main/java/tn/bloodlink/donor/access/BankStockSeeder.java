package tn.bloodlink.donor.access;

import tn.bloodlink.donor.integration.ProjectionRecorder;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Gives every blood bank its 8 stock rows at startup, only for the missing (bank, blood type) pairs,
 * so the feature works at once on an existing database and for banks validated later on (a bank added
 * after startup gets its rows the next time its stock is read, see BankStockController).
 */
@Component
@Order(101)
public class BankStockSeeder implements CommandLineRunner {
    static final int DEFAULT_THRESHOLD = 10;

    /** Same example quantities as the stock service: O- is low on purpose for the demo. */
    static final Map<String, Integer> INITIAL = new LinkedHashMap<>();
    static {
        INITIAL.put("A+", 30);
        INITIAL.put("A-", 12);
        INITIAL.put("B+", 25);
        INITIAL.put("B-", 9);
        INITIAL.put("AB+", 15);
        INITIAL.put("AB-", 6);
        INITIAL.put("O+", 40);
        INITIAL.put("O-", 4);
    }

    private final PlaceRepository places;
    private final BankStockRepository stocks;
    private final ProjectionRecorder projections;

    public BankStockSeeder(PlaceRepository places, BankStockRepository stocks, ProjectionRecorder projections) {
        this.projections = projections;
        this.places = places;
        this.stocks = stocks;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void run(String... args) {
        for (Place p : places.findByKindOrderByName(Place.Kind.BANK)) ensureRows(p.getCode());
    }

    /** Creates the missing rows of one bank; safe to call several times. */
    @org.springframework.transaction.annotation.Transactional
    public void ensureRows(String bankCode) {
        INITIAL.forEach((type, units) -> {
            if (stocks.findByPlaceCodeIgnoreCaseAndBloodType(bankCode, type).isEmpty()) {
                projections.stock(stocks.save(new BankStock(bankCode, type, units, DEFAULT_THRESHOLD)));
            }
        });
    }
}
