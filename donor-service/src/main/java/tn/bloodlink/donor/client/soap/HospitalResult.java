package tn.bloodlink.donor.client.soap;

public record HospitalResult(
        long requestId,
        String status,
        String message,
        boolean degraded
) {
    public HospitalResult(long requestId, String status, String message) {
        this(requestId, status, message, false);
    }

    public static HospitalResult pending(String reason) {
        return new HospitalResult(
                0L,
                "PENDING",
                reason,
                true
        );
    }
}