package com.restaurant.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * One coordinate of a planned delivery route. Stored as an ordered element
 * collection so the route snapshot survives later road-network changes.
 */
@Embeddable
public class DeliveryRoutePoint {

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    public DeliveryRoutePoint() {
    }

    public DeliveryRoutePoint(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }
}
