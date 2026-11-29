
package tn.bloodlink.donor.client.soap;

public record HospitalResult(
        long requestId,
        String status,
        String message
) {
}
