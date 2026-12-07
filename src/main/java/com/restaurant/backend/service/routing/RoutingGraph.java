package com.restaurant.backend.service.routing;

import java.util.*;

/**
 * In-memory road network. Nodes are junctions and edges are directed road
 * segments; bidirectional roads are expanded into two directed edges by the
 * constructor.
 */
public final class RoutingGraph {

    private final Map<Long, Node> nodes;
    private final Map<Long, List<Edge>> adjacency;

    public RoutingGraph(Collection<Node> nodes, Collection<EdgeSpec> edges) {
        Map<Long, Node> nodeMap = new LinkedHashMap<>();
        for (Node node : nodes) {
            if (node == null) {
                throw new IllegalArgumentException("Road node must not be null");
            }
            if (nodeMap.put(node.id(), node) != null) {
                throw new IllegalArgumentException("Duplicate road node id: " + node.id());
            }
        }
        if (nodeMap.isEmpty()) {
            throw new IllegalArgumentException("A routing graph needs at least one node");
        }

        Map<Long, List<Edge>> adjacencyMap = new LinkedHashMap<>();
        for (Long nodeId : nodeMap.keySet()) {
            adjacencyMap.put(nodeId, new ArrayList<>());
        }

        for (EdgeSpec spec : edges) {
            if (spec == null) {
                throw new IllegalArgumentException("Road edge must not be null");
            }
            if (!nodeMap.containsKey(spec.fromNodeId()) || !nodeMap.containsKey(spec.toNodeId())) {
                throw new IllegalArgumentException("Road edge references an unknown node");
            }
            if (spec.fromNodeId() == spec.toNodeId()) {
                throw new IllegalArgumentException("A road edge must connect two different nodes");
            }
            if (!Double.isFinite(spec.distanceMeters()) || spec.distanceMeters() <= 0) {
                throw new IllegalArgumentException("Road edge distance must be a positive number");
            }
            if (!Double.isFinite(spec.speedKph()) || spec.speedKph() <= 0) {
                throw new IllegalArgumentException("Road edge speed must be a positive number");
            }
            adjacencyMap.get(spec.fromNodeId()).add(new Edge(
                    spec.fromNodeId(), spec.toNodeId(), spec.distanceMeters(), spec.speedKph(), spec.roadName()));
            if (spec.bidirectional()) {
                adjacencyMap.get(spec.toNodeId()).add(new Edge(
                        spec.toNodeId(), spec.fromNodeId(), spec.distanceMeters(), spec.speedKph(), spec.roadName()));
            }
        }

        Map<Long, List<Edge>> immutableAdjacency = new LinkedHashMap<>();
        adjacencyMap.forEach((nodeId, edgesFromNode) ->
                immutableAdjacency.put(nodeId, List.copyOf(edgesFromNode)));

        this.nodes = Collections.unmodifiableMap(nodeMap);
        this.adjacency = Collections.unmodifiableMap(immutableAdjacency);
    }

    public Node node(long nodeId) {
        Node node = nodes.get(nodeId);
        if (node == null) {
            throw new IllegalArgumentException("Unknown road node: " + nodeId);
        }
        return node;
    }

    public List<Edge> edgesFrom(long nodeId) {
        return adjacency.getOrDefault(nodeId, List.of());
    }

    public Collection<Node> nodes() {
        return nodes.values();
    }

    /** Snaps an arbitrary coordinate to the closest junction. */
    public Node nearestNode(RoutePoint point) {
        Node nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (Node node : nodes.values()) {
            double distance = GeoUtils.haversineMeters(
                    point.latitude(), point.longitude(), node.latitude(), node.longitude());
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = node;
            }
        }
        if (nearest == null) {
            throw new IllegalStateException("The road network has no nodes");
        }
        return nearest;
    }

    public record Node(long id, String name, double latitude, double longitude) {
    }

    public record Edge(long fromNodeId, long toNodeId, double distanceMeters, double speedKph, String roadName) {
    }

    public record EdgeSpec(long fromNodeId, long toNodeId, double distanceMeters, double speedKph,
                           String roadName, boolean bidirectional) {
    }
}
