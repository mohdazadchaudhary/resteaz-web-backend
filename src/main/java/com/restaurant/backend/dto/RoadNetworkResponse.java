package com.restaurant.backend.dto;

import java.util.List;

/**
 * The road network used for local routing, shaped for map rendering.
 */
public record RoadNetworkResponse(List<Node> nodes, List<Edge> edges) {

    public record Node(Long id, String name, double latitude, double longitude) {
    }

    public record Edge(Long id, Long fromNodeId, Long toNodeId, String roadName,
                       double distanceMeters, double speedKph, boolean bidirectional) {
    }
}
