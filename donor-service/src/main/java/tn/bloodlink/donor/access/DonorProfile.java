package tn.bloodlink.donor.access;

import jakarta.persistence.*;

/** Extra data for a donor (unique login code + location). NEW table "donor_profiles"; the existing donors table is not touched. */
@Entity
@Table(name = "donor_profiles")
public class DonorProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private Long donorId;
    @Column(nullable = false, unique = true, length = 20)
    private String code;
    @Column(nullable = false)
    private String city;
    private double latitude;
    private double longitude;

    protected DonorProfile() {
    }

    public DonorProfile(Long donorId, String code, String city, double latitude, double longitude) {
        this.donorId = donorId; this.code = code; this.city = city; this.latitude = latitude; this.longitude = longitude;
    }

    public Long getDonorId() { return donorId; }
    public String getCode() { return code; }
    public String getCity() { return city; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public void moveTo(String city, double latitude, double longitude) { this.city = city; this.latitude = latitude; this.longitude = longitude; }
}
