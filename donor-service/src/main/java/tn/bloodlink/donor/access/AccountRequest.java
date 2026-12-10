package tn.bloodlink.donor.access;

import jakarta.persistence.*;
import java.time.Instant;

/** A public request for a hospital or blood bank account. NEW table "account_requests". PENDING requests give no access to anything. */
@Entity
@Table(name = "account_requests")
public class AccountRequest {
    public enum Status { PENDING, APPROVED, REJECTED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Place.Kind kind;
    @Column(nullable = false)
    private String institutionName;
    @Column(nullable = false)
    private String city;
    @Column(nullable = false)
    private String contactName;
    @Column(nullable = false)
    private String email;
    /** Registration / licence number given as proof. Checked by the administrator, not by the program. */
    @Column(nullable = false)
    private String proofNumber;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.PENDING;
    private String note;
    private String placeCode;
    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
    private Instant decidedAt;
    /** Password chosen by the applicant (hash only). Null on requests made before this field existed. */
    private String passwordHash;

    protected AccountRequest() {
    }

    public AccountRequest(Place.Kind kind, String institutionName, String city, String contactName, String email, String proofNumber) {
        this.kind = kind; this.institutionName = institutionName; this.city = city;
        this.contactName = contactName; this.email = email; this.proofNumber = proofNumber;
    }

    public AccountRequest(Place.Kind kind, String institutionName, String city, String contactName, String email, String proofNumber, String passwordHash) {
        this(kind, institutionName, city, contactName, email, proofNumber);
        this.passwordHash = passwordHash;
    }

    public String getPasswordHash() { return passwordHash; }
    public Long getId() { return id; }
    public Place.Kind getKind() { return kind; }
    public String getInstitutionName() { return institutionName; }
    public String getCity() { return city; }
    public String getContactName() { return contactName; }
    public String getEmail() { return email; }
    public String getProofNumber() { return proofNumber; }
    public Status getStatus() { return status; }
    public String getNote() { return note; }
    public String getPlaceCode() { return placeCode; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDecidedAt() { return decidedAt; }

    public void approve(String placeCode) { this.status = Status.APPROVED; this.placeCode = placeCode; this.decidedAt = Instant.now(); }
    public void reject(String note) { this.status = Status.REJECTED; this.note = note; this.decidedAt = Instant.now(); }
}
