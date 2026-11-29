package tn.bloodlink.donor.client.grpc;

public record StockInfo(
        String bloodType,
        int units,
        boolean urgent,
        boolean found,
        boolean degraded
) {
    public static StockInfo unknown(String bloodType) {
        return new StockInfo(bloodType, 0, false, false, true);
    }

    public static StockInfo notFound(String bloodType) {
        return new StockInfo(bloodType, 0, false, false, false);
    }
}