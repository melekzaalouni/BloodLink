package tn.bloodlink.donor.access;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Stock of ONE blood bank, per blood type (v6): the stock is no longer one global stock, each bank
 * (table places, kind BANK) has its own 8 rows. A hospital reads a bank's stock before sending a
 * request; the bank's stock is reserved when it accepts a request (BankRequest).
 */
@Entity
@Table(name = "bank_stocks", uniqueConstraints = @UniqueConstraint(columnNames = { "placeCode", "bloodType" }))
public class BankStock {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Code of the blood bank (Place.code, kind BANK), e.g. B-3001. */
    @Column(nullable = false, length = 20)
    private String placeCode;
    @Column(nullable = false, length = 3)
    private String bloodType;
    @Column(nullable = false)
    private int units;
    @Column(nullable = false)
    private int threshold;
    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected BankStock() {
    }

    public BankStock(String placeCode, String bloodType, int units, int threshold) {
        this.placeCode = placeCode;
        this.bloodType = bloodType;
        this.units = units;
        this.threshold = threshold;
    }

    /** The stock is urgent when the units are strictly under the threshold. */
    public boolean isUrgent() {
        return units < threshold;
    }

    /** delta positive = units in, negative = units out. Throws when the result would be negative. */
    public void changeUnits(int delta) {
        int result = units + delta;
        if (result < 0) throw new IllegalArgumentException("stock cannot go under 0");
        this.units = result;
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getPlaceCode() { return placeCode; }
    public String getBloodType() { return bloodType; }
    public int getUnits() { return units; }
    public int getThreshold() { return threshold; }
    public Instant getUpdatedAt() { return updatedAt; }
}
