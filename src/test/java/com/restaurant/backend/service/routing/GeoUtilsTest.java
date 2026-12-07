package com.restaurant.backend.service.routing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GeoUtilsTest {

    @Test
    void haversineApproximatesOneDegreeOfLatitude() {
        double meters = GeoUtils.haversineMeters(12.9000, 77.5000, 13.9000, 77.5000);

        assertEquals(111_195, meters, 500);
    }

    @Test
    void turnDegreesIsSignedAndNormalized() {
        assertEquals(90.0, GeoUtils.turnDegrees(0, 90), 0.001);
        assertEquals(20.0, GeoUtils.turnDegrees(350, 10), 0.001);
        assertEquals(-20.0, GeoUtils.turnDegrees(10, 350), 0.001);
        assertEquals(180.0, Math.abs(GeoUtils.turnDegrees(0, 180)), 0.001);
    }

    @Test
    void compassDirectionUsesEightPoints() {
        assertEquals("N", GeoUtils.compassDirection(0));
        assertEquals("E", GeoUtils.compassDirection(90));
        assertEquals("SW", GeoUtils.compassDirection(225));
        assertEquals("N", GeoUtils.compassDirection(359));
    }
}
