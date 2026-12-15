package tn.bloodlink.donor.integration;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "projection_outbox", indexes = @Index(columnList = "nextAttempt, id"))
public class ProjectionEvent {
    public enum Kind { STOCK, REQUEST }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10) private Kind kind;
    @Column(nullable = false, length = 20) private String bankCode;
    @Column(length = 20) private String hospitalCode;
    private Long requestId;
    @Column(nullable = false, length = 3) private String bloodType;
    @Column(nullable = false) private int units;
    private Integer threshold;
    @Column(length = 10) private String state;
    @Column(nullable = false) private Instant nextAttempt = Instant.now();
    @Column(nullable = false) private int attempts;

    protected ProjectionEvent() { }
    static ProjectionEvent stock(String bank, String type, int units, int threshold) {
        var event = new ProjectionEvent();
        event.kind = Kind.STOCK; event.bankCode = bank; event.bloodType = type; event.units = units; event.threshold = threshold;
        return event;
    }
    static ProjectionEvent request(long id, String bank, String hospital, String type, int units, String state) {
        var event = new ProjectionEvent();
        event.kind = Kind.REQUEST; event.requestId = id; event.bankCode = bank; event.hospitalCode = hospital;
        event.bloodType = type; event.units = units; event.state = state;
        return event;
    }
    void retry(Instant now, int maxDelaySeconds) {
        attempts = Math.min(attempts + 1, 10);
        nextAttempt = now.plusSeconds(Math.min(maxDelaySeconds, 1L << attempts));
    }
    public Long getId() { return id; }
    public Kind getKind() { return kind; }
    public String getBankCode() { return bankCode; }
    public String getHospitalCode() { return hospitalCode; }
    public Long getRequestId() { return requestId; }
    public String getBloodType() { return bloodType; }
    public int getUnits() { return units; }
    public Integer getThreshold() { return threshold; }
    public String getState() { return state; }
}
