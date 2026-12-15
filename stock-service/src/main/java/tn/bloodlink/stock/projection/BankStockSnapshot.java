package tn.bloodlink.stock.projection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "bank_stock_projection")
public class BankStockSnapshot {
    @Id @Column(length = 48) private String id;
    @Column(nullable = false, length = 20) private String bankCode;
    @Column(nullable = false, length = 3) private String bloodType;
    @Column(nullable = false) private int units;
    @Column(nullable = false) private int threshold;
    @Column(nullable = false) private long revision;

    protected BankStockSnapshot() { }
    BankStockSnapshot(String bankCode, String bloodType) {
        this.id = bankCode + ":" + bloodType;
        this.bankCode = bankCode;
        this.bloodType = bloodType;
    }
    long apply(long version, int newUnits, int newThreshold) {
        if (version > revision) { revision = version; units = newUnits; threshold = newThreshold; }
        return revision;
    }
    public int getUnits() { return units; }
    public long getRevision() { return revision; }
}
