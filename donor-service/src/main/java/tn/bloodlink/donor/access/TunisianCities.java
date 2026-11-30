package tn.bloodlink.donor.access;

import java.util.Map;
import java.util.Optional;

/** City -> {latitude, longitude}. Same list as the website. */
public final class TunisianCities {
    private static final Map<String, double[]> CITIES = Map.of(
            "Tunis", new double[] { 36.8065, 10.1815 }, "Sousse", new double[] { 35.8256, 10.6084 },
            "Monastir", new double[] { 35.7643, 10.8113 }, "Mahdia", new double[] { 35.5047, 11.0622 },
            "Sfax", new double[] { 34.7406, 10.7603 }, "Kairouan", new double[] { 35.6781, 10.0963 },
            "Nabeul", new double[] { 36.4513, 10.7357 }, "Bizerte", new double[] { 37.2744, 9.8739 },
            "Gabès", new double[] { 33.8815, 10.0982 }, "Gafsa", new double[] { 34.425, 8.7842 });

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
