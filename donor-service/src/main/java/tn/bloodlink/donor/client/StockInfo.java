package tn.bloodlink.donor.client;

/**
 * Résultat d'un appel à stock-service, sans exception :
 * - found    : le groupe existe dans le stock
 * - degraded : le stock était injoignable, la valeur est une réponse de repli
 */
public record StockInfo(String bloodType, int units, boolean urgent, boolean found, boolean degraded) {

    public static StockInfo unknown(String type) {
        return new StockInfo(type, 0, false, false, true);
    }

    public static StockInfo notFound(String type) {
        return new StockInfo(type, 0, false, false, false);
    }
}
