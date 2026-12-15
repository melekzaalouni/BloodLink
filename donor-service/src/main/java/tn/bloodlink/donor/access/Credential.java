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
    // Existing rows have a null version until the next password change.
    @Column(length = 36)
    private String sessionVersion;
    @Column(length = 64, unique = true)
    private String resetDigest;
    private java.time.Instant resetExpiresAt;
    private String resetEmail;

    protected Credential() {
    }

    public Credential(String role, String code, String passwordHash) {
        this.role = role; this.code = code; this.passwordHash = passwordHash;
        this.sessionVersion = java.util.UUID.randomUUID().toString();
    }

    public String getRole() { return role; }
    public String getCode() { return code; }
    public String getPasswordHash() { return passwordHash; }
    public String getSessionVersion() { return sessionVersion == null ? "" : sessionVersion; }
    public void changePassword(String hash) {
        passwordHash = hash;
        sessionVersion = java.util.UUID.randomUUID().toString();
        clearReset();
    }
    String getResetEmail() { return resetEmail; }
    boolean hasLiveReset(java.time.Instant now) { return resetExpiresAt != null && now.isBefore(resetExpiresAt); }
    void issueReset(String digest, java.time.Instant expiresAt, String email) {
        resetDigest = digest;
        resetExpiresAt = expiresAt;
        resetEmail = email;
    }
    void clearReset() { issueReset(null, null, null); }
}
