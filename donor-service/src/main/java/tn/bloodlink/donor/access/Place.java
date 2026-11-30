package tn.bloodlink.donor.access;

import jakarta.persistence.*;

/** A hospital or a blood bank, with the doctor/manager e-mail used to log in and a location. NEW table "places". */
@Entity
@Table(name = "places", uniqueConstraints = @UniqueConstraint(columnNames = { "kind", "code" }))
public class Place {
    public enum Kind { HOSPITAL, BANK }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Kind kind;
    /** Unique code, e.g. H-2001 (hospital) or B-3001 (bank). */
    @Column(nullable = false, length = 20)
    private String code;
    /** Must match BloodRequest.hospitalName for hospitals. */
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private String city;
    private double latitude;
    private double longitude;
    /** E-mail of the doctor (hospital) or manager (bank) who logs in. */
    @Column(nullable = false)
    private String contactEmail;

    protected Place() {
    }

    public Place(Kind kind, String code, String name, String city, double latitude, double longitude, String contactEmail) {
        this.kind = kind; this.code = code; this.name = name; this.city = city;
        this.latitude = latitude; this.longitude = longitude; this.contactEmail = contactEmail;
    }

    public Long getId() { return id; }
    public Kind getKind() { return kind; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getCity() { return city; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public String getContactEmail() { return contactEmail; }
    public void update(String contactEmail, String city, double latitude, double longitude) {
        this.contactEmail = contactEmail; this.city = city; this.latitude = latitude; this.longitude = longitude;
    }
}
