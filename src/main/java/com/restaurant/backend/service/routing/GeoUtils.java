package com.restaurant.backend.service.routing;

/**
 * Spherical geometry helpers used by the road-network router and turn
 * instructions.
 */
public final class GeoUtils {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private GeoUtils() {
    }

    /** Great-circle distance in meters between two coordinates. */
    public static double haversineMeters(double latitude1, double longitude1,
                                         double latitude2, double longitude2) {
        double latitudeDelta = Math.toRadians(latitude2 - latitude1);
        double longitudeDelta = Math.toRadians(longitude2 - longitude1);
        double sinLatitude = Math.sin(latitudeDelta / 2);
        double sinLongitude = Math.sin(longitudeDelta / 2);
        double a = sinLatitude * sinLatitude
                + Math.cos(Math.toRadians(latitude1)) * Math.cos(Math.toRadians(latitude2))
                * sinLongitude * sinLongitude;
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /** Initial bearing from the first coordinate to the second, in degrees (0 = north). */
    public static double initialBearingDegrees(double latitude1, double longitude1,
                                               double latitude2, double longitude2) {
        double phi1 = Math.toRadians(latitude1);
        double phi2 = Math.toRadians(latitude2);
        double deltaLongitude = Math.toRadians(longitude2 - longitude1);
        double y = Math.sin(deltaLongitude) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2)
                - Math.sin(phi1) * Math.cos(phi2) * Math.cos(deltaLongitude);
        double bearing = Math.toDegrees(Math.atan2(y, x));
        return (bearing + 360.0) % 360.0;
    }

    /** Signed turn from one bearing to the next in degrees: positive is right, negative is left. */
    public static double turnDegrees(double fromBearing, double toBearing) {
        return ((toBearing - fromBearing + 540.0) % 360.0) - 180.0;
    }

    public static String compassDirection(double bearing) {
        int index = (int) Math.round(((bearing % 360.0) + 360.0) % 360.0 / 45.0) % COMPASS.length;
        return COMPASS[index];
    }
}
