package tn.bloodlink.donor.access;

import jakarta.persistence.*;
import java.time.Instant;

/** A doctor / staff member invited by a validated hospital or blood bank. NEW table "staff_members". Login: same role as the institution, own code. */
@Entity
@Table(name = "staff_members")
public class StaffMember {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** HOSPITAL or BANK (same as the institution). */
    @Column(nullable = false, length = 10)
    private String role;
    @Column(nullable = false, length = 20)
    private String placeCode;
    @Column(nullable = false, unique = true, length = 30)
    private String code;
    @Column(nullable = false)
    private String fullName;
    @Column(nullable = false)
    private String email;
    /** ACTIVE or PENDING. Null (rows created before this field existed) means ACTIVE. */
    @Column(length = 10)
    private String status;
    /** National ID card number (8 digits), unique. Null for accounts created before this field existed. */
    @Column(length = 8, unique = true)
    private String cin;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected StaffMember() {
    }

    public StaffMember(String role, String placeCode, String code, String fullName, String email) {
        this.role = role; this.placeCode = placeCode; this.code = code; this.fullName = fullName; this.email = email;
    }

    public StaffMember(String role, String placeCode, String code, String fullName, String email, String status) {
        this(role, placeCode, code, fullName, email);
        this.status = status;
    }

    public String getStatus() { return status == null ? "ACTIVE" : status; }
    public boolean isActive() { return "ACTIVE".equals(getStatus()); }
    public void activate() { this.status = "ACTIVE"; }
    public String getCin() { return cin; }
    public void setCin(String cin) { this.cin = cin; }
    public String getRole() { return role; }
    public String getPlaceCode() { return placeCode; }
    public String getCode() { return code; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public Instant getCreatedAt() { return createdAt; }
}
