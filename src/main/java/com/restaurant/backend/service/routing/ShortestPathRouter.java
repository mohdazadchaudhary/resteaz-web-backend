package com.restaurant.backend.service.routing;

import com.restaurant.backend.entity.RoutePreference;

import java.util.*;

/**
 * Dijkstra shortest-path search over a {@link RoutingGraph}. The optimization
 * goal is either travelled distance or travel time; the returned path always
 * reports both.
 */
public final class ShortestPathRouter {

    public PathResult findPath(RoutingGraph graph, long fromNodeId, long toNodeId,
                               RoutePreference preference) {
        RoutePreference effectivePreference = preference == null
                ? RoutePreference.SHORTEST_DISTANCE
                : preference;

        if (fromNodeId == toNodeId) {
            return new PathResult(List.of(fromNodeId), List.of(), 0.0, 0.0);
        }

        Map<Long, Double> bestWeight = new HashMap<>();
        Map<Long, Long> previousNode = new HashMap<>();
        Map<Long, RoutingGraph.Edge> previousEdge = new HashMap<>();
        Set<Long> settled = new HashSet<>();
        PriorityQueue<QueueEntry> queue = new PriorityQueue<>(Comparator.comparingDouble(QueueEntry::weight));

        bestWeight.put(fromNodeId, 0.0);
        queue.add(new QueueEntry(fromNodeId, 0.0));

        while (!queue.isEmpty()) {
            QueueEntry entry = queue.poll();
            if (!settled.add(entry.nodeId())) {
                continue;
            }
            if (entry.nodeId() == toNodeId) {
                break;
            }
            for (RoutingGraph.Edge edge : graph.edgesFrom(entry.nodeId())) {
                double candidate = entry.weight() + weight(edge, effectivePreference);
                if (candidate < bestWeight.getOrDefault(edge.toNodeId(), Double.POSITIVE_INFINITY)) {
                    bestWeight.put(edge.toNodeId(), candidate);
                    previousNode.put(edge.toNodeId(), entry.nodeId());
                    previousEdge.put(edge.toNodeId(), edge);
                    queue.add(new QueueEntry(edge.toNodeId(), candidate));
                }
            }
        }

        if (!bestWeight.containsKey(toNodeId)) {
            throw new RouteNotFoundException("No route exists between the selected points");
        }

        LinkedList<Long> nodePath = new LinkedList<>();
        LinkedList<RoutingGraph.Edge> edgePath = new LinkedList<>();
        long cursor = toNodeId;
        nodePath.addFirst(cursor);
        while (cursor != fromNodeId) {
            RoutingGraph.Edge edge = previousEdge.get(cursor);
            Long parent = previousNode.get(cursor);
            if (edge == null || parent == null) {
                throw new RouteNotFoundException("No route exists between the selected points");
            }
            edgePath.addFirst(edge);
            cursor = parent;
            nodePath.addFirst(cursor);
        }

        double distanceMeters = edgePath.stream()
                .mapToDouble(RoutingGraph.Edge::distanceMeters)
                .sum();
        double durationSeconds = edgePath.stream()
                .mapToDouble(ShortestPathRouter::travelSeconds)
                .sum();
        return new PathResult(List.copyOf(nodePath), List.copyOf(edgePath), distanceMeters, durationSeconds);
    }

    private static double weight(RoutingGraph.Edge edge, RoutePreference preference) {
        return preference == RoutePreference.FASTEST_TIME
                ? travelSeconds(edge)
                : edge.distanceMeters();
    }

    /** Travel time in seconds for one edge at its speed limit. */
    public static double travelSeconds(RoutingGraph.Edge edge) {
        double metersPerSecond = edge.speedKph() * 1000.0 / 3600.0;
        return edge.distanceMeters() / metersPerSecond;
    }

    public record PathResult(List<Long> nodeIds, List<RoutingGraph.Edge> edges,
                             double distanceMeters, double durationSeconds) {
    }

    private record QueueEntry(long nodeId, double weight) {
    }
}
