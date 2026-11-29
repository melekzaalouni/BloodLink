package tn.bloodlink.donor.client.grpc;

public record StockInfo(
        String bloodType,
        int units,
        int threshold,
        boolean urgent,
        long updatedAtEpoch
) {
}