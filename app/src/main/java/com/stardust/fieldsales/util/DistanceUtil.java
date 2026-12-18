package com.stardust.fieldsales.util;

/**
 * Pure-Java geodesic distance helper and geofence threshold constants.
 * Implemented with the Haversine formula instead of {@code android.location.Location}
 * so distance calculations can be verified directly in fast JVM unit tests.
 */
public class DistanceUtil {
    /** Maximum allowed distance (in meters) for a normal in-range shop check-in. */
    public static final float OUT_OF_RANGE_THRESHOLD_METERS = 150.0f;

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    /**
     * Calculates the great-circle distance in meters between two WGS84 coordinates.
     */
    public static float distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return (float) (EARTH_RADIUS_METERS * c);
    }

    /**
     * Returns true when the check-in distance exceeds {@link #OUT_OF_RANGE_THRESHOLD_METERS}.
     */
    public static boolean isOutOfRange(float distanceMeters) {
        return distanceMeters > OUT_OF_RANGE_THRESHOLD_METERS;
    }

    /**
     * Formats distance cleanly for UI badges (e.g., {@code 42 m} or {@code 1.4 km}).
     */
    public static String formatDistance(float meters) {
        if (meters >= 1000f) {
            return String.format(java.util.Locale.US, "%.1f km", meters / 1000f);
        }
        return String.format(java.util.Locale.US, "%.0f m", meters);
    }
}
