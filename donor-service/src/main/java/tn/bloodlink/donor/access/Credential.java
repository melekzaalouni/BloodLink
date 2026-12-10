package tn.bloodlink.donor.access;

import jakarta.persistence.*;

/** Password hash of one account (role + code). NEW table "credentials". Never stores a clear password. */
@Entity
@Table(name = "credentials", uniqueConstraints = @UniqueConstraint(columnNames = { "role", "code" }))
public class Credential {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 10)
    private String role;
    @Column(nullable = false, length = 20)
    private String code;
    @Column(nullable = false)
    private String passwordHash;

    protected Credential() {
    }

    public Credential(String role, String code, String passwordHash) {
        this.role = role; this.code = code; this.passwordHash = passwordHash;
    }

    public String getRole() { return role; }
    public String getCode() { return code; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String h) { this.passwordHash = h; }
}
