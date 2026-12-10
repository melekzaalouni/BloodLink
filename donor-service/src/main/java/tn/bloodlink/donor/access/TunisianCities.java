package tn.bloodlink.donor.access;

import java.util.Map;
import java.util.Optional;

/** Governorate (region) -> {latitude, longitude} of its main city. The 24 governorates of Tunisia, same list as the website. */
public final class TunisianCities {
    private static final Map<String, double[]> CITIES = Map.ofEntries(
            Map.entry("Tunis", new double[] { 36.8065, 10.1815 }), Map.entry("Ariana", new double[] { 36.8665, 10.1647 }), Map.entry("Ben Arous", new double[] { 36.7531, 10.2189 }),
            Map.entry("Manouba", new double[] { 36.8101, 10.0956 }), Map.entry("Nabeul", new double[] { 36.4513, 10.7357 }), Map.entry("Zaghouan", new double[] { 36.4029, 10.1429 }),
            Map.entry("Bizerte", new double[] { 37.2744, 9.8739 }), Map.entry("Béja", new double[] { 36.7256, 9.1817 }), Map.entry("Jendouba", new double[] { 36.5011, 8.7802 }),
            Map.entry("Le Kef", new double[] { 36.1742, 8.7049 }), Map.entry("Siliana", new double[] { 36.0849, 9.3708 }), Map.entry("Sousse", new double[] { 35.8256, 10.6084 }),
            Map.entry("Monastir", new double[] { 35.7643, 10.8113 }), Map.entry("Mahdia", new double[] { 35.5047, 11.0622 }), Map.entry("Sfax", new double[] { 34.7406, 10.7603 }),
            Map.entry("Kairouan", new double[] { 35.6781, 10.0963 }), Map.entry("Kasserine", new double[] { 35.1676, 8.8365 }), Map.entry("Sidi Bouzid", new double[] { 35.0382, 9.4849 }),
            Map.entry("Gabès", new double[] { 33.8815, 10.0982 }), Map.entry("Médenine", new double[] { 33.3549, 10.5055 }), Map.entry("Tataouine", new double[] { 32.9297, 10.4518 }),
            Map.entry("Gafsa", new double[] { 34.425, 8.7842 }), Map.entry("Tozeur", new double[] { 33.9197, 8.1335 }), Map.entry("Kébili", new double[] { 33.7044, 8.969 }));

    private TunisianCities() {
    }

    public static Optional<double[]> find(String city) {
        return Optional.ofNullable(CITIES.get(city));
    }

    /** Great-circle distance in km (haversine). */
    public static double km(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371, dLat = Math.toRadians(lat2 - lat1), dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return r * 2 * Math.asin(Math.sqrt(a));
    }
}
