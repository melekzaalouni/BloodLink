package tn.bloodlink.donor.access;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * A blood request sent by ONE hospital to ONE chosen blood bank (v6). The bank answers:
 * SENT -> ACCEPTED or REFUSED, then ACCEPTED -> DELIVERED. The bank reserves the units in its own
 * stock (BankStock) when it accepts. Institutions are linked by their business code (H-2001, B-3001),
 * never by a foreign key, like staff_members.
 */
@Entity
@Table(name = "bank_requests")
public class BankRequest {
    public enum State { SENT, ACCEPTED, REFUSED, DELIVERED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 20)
    private String hospitalCode;
    @Column(nullable = false, length = 20)
    private String bankCode;
    @Column(nullable = false, length = 3)
    private String bloodType;
    @Column(nullable = false)
    private int units;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private State status = State.SENT;
    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected BankRequest() {
    }

    public BankRequest(String hospitalCode, String bankCode, String bloodType, int units) {
        this.hospitalCode = hospitalCode;
        this.bankCode = bankCode;
        this.bloodType = bloodType;
        this.units = units;
    }

    public void moveTo(State next) {
        this.status = next;
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getHospitalCode() { return hospitalCode; }
    public String getBankCode() { return bankCode; }
    public String getBloodType() { return bloodType; }
    public int getUnits() { return units; }
    public State getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
