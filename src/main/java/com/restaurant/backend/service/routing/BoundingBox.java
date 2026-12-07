package com.restaurant.backend.service.routing;

/**
 * Geographic viewport used to filter the road network for map rendering.
 */
public record BoundingBox(double minLatitude, double minLongitude,
                          double maxLatitude, double maxLongitude) {

    public BoundingBox {
        if (!Double.isFinite(minLatitude) || !Double.isFinite(minLongitude)
                || !Double.isFinite(maxLatitude) || !Double.isFinite(maxLongitude)) {
            throw new IllegalArgumentException("Bounding box coordinates must be finite numbers");
        }
        if (minLatitude < -90 || maxLatitude > 90 || minLongitude < -180 || maxLongitude > 180) {
            throw new IllegalArgumentException("Bounding box coordinates are out of range");
        }
        if (minLatitude >= maxLatitude) {
            throw new IllegalArgumentException("minLatitude must be less than maxLatitude");
        }
        if (minLongitude >= maxLongitude) {
            throw new IllegalArgumentException("minLongitude must be less than maxLongitude");
        }
    }

    /**
     * Builds a box when all four values are present, returns null when none are
     * present, and rejects partially supplied boxes.
     */
    public static BoundingBox ofNullable(Double minLatitude, Double minLongitude,
                                         Double maxLatitude, Double maxLongitude) {
        boolean anySupplied = minLatitude != null || minLongitude != null
                || maxLatitude != null || maxLongitude != null;
        if (!anySupplied) {
            return null;
        }
        if (minLatitude == null || minLongitude == null
                || maxLatitude == null || maxLongitude == null) {
            throw new IllegalArgumentException(
                    "All four bounding box parameters are required together");
        }
        return new BoundingBox(minLatitude, minLongitude, maxLatitude, maxLongitude);
    }
}
