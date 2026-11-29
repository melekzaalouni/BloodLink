package tn.bloodlink.donor.client.soap;

public record HospitalStatusResult(
        long requestId,
        String status,
        String bloodType,
        int units
) {
}