package tn.bloodlink.donor.access;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Answer of the blood bank manager for ONE appointment: the donor came and gave blood (PRESENT) or not (ABSENT).
 * NEW table "donation_validations": the existing appointments table and its status enum are not touched.
 * One row per appointment at most (unique), so an appointment cannot be validated twice.
 */
@Entity
@Table(name = "donation_validations", uniqueConstraints = @UniqueConstraint(columnNames = "appointmentId"))
public class DonationValidation {
    public static final String PRESENT = "PRESENT";
    public static final String ABSENT = "ABSENT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long appointmentId;
    @Column(nullable = false)
    private Long donorId;
    @Column(nullable = false, length = 20)
    private String bankCode;
    /** PRESENT or ABSENT (plain text on purpose, no enum check constraint). */
    @Column(nullable = false, length = 10)
    private String outcome;
    /** Login code of the manager who validated. */
    @Column(nullable = false, length = 40)
    private String validatedBy;
    @Column(nullable = false)
    private Instant validatedAt = Instant.now();

    protected DonationValidation() {
    }

    public DonationValidation(Long appointmentId, Long donorId, String bankCode, String outcome, String validatedBy) {
        this.appointmentId = appointmentId;
        this.donorId = donorId;
        this.bankCode = bankCode;
        this.outcome = outcome;
        this.validatedBy = validatedBy;
    }

    public Long getId() { return id; }
    public Long getAppointmentId() { return appointmentId; }
    public Long getDonorId() { return donorId; }
    public String getBankCode() { return bankCode; }
    public String getOutcome() { return outcome; }
    public String getValidatedBy() { return validatedBy; }
    public Instant getValidatedAt() { return validatedAt; }
}
