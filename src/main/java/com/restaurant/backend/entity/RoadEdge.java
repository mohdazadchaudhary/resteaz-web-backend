package com.restaurant.backend.entity;

import jakarta.persistence.*;

/**
 * A road segment between two junctions. Distance is stored in meters and the
 * speed limit in km/h so both shortest-distance and fastest-time routes can be
 * computed from the same network.
 */
@Entity
@Table(name = "road_edges", indexes = {
        @Index(name = "idx_road_edges_from_node", columnList = "from_node_id"),
        @Index(name = "idx_road_edges_to_node", columnList = "to_node_id")
})
public class RoadEdge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "from_node_id", nullable = false)
    private RoadNode fromNode;

    @ManyToOne(optional = false)
    @JoinColumn(name = "to_node_id", nullable = false)
    private RoadNode toNode;

    @Column(nullable = false)
    private double distanceMeters;

    @Column(nullable = false)
    private double speedKph;

    @Column(length = 120)
    private String roadName;

    @Column(nullable = false)
    private boolean bidirectional = true;

    public RoadEdge() {
    }

    public RoadEdge(RoadNode fromNode, RoadNode toNode, double distanceMeters, double speedKph,
                    String roadName, boolean bidirectional) {
        this.fromNode = fromNode;
        this.toNode = toNode;
        this.distanceMeters = distanceMeters;
        this.speedKph = speedKph;
        this.roadName = roadName;
        this.bidirectional = bidirectional;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public RoadNode getFromNode() {
        return fromNode;
    }

    public void setFromNode(RoadNode fromNode) {
        this.fromNode = fromNode;
    }

    public RoadNode getToNode() {
        return toNode;
    }

    public void setToNode(RoadNode toNode) {
        this.toNode = toNode;
    }

    public double getDistanceMeters() {
        return distanceMeters;
    }

    public void setDistanceMeters(double distanceMeters) {
        this.distanceMeters = distanceMeters;
    }

    public double getSpeedKph() {
        return speedKph;
    }

    public void setSpeedKph(double speedKph) {
        this.speedKph = speedKph;
    }

    public String getRoadName() {
        return roadName;
    }

    public void setRoadName(String roadName) {
        this.roadName = roadName;
    }

    public boolean isBidirectional() {
        return bidirectional;
    }

    public void setBidirectional(boolean bidirectional) {
        this.bidirectional = bidirectional;
    }
}
