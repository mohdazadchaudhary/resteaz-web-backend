package com.restaurant.backend.service.routing;

import com.restaurant.backend.entity.RoadEdge;
import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.repository.RoadEdgeRepository;
import com.restaurant.backend.repository.RoadNodeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Routes over the road network stored in PostgreSQL. The graph is cached in
 * memory after the first request because road data changes rarely; call
 * {@link #invalidateNetworkCache()} after editing the network.
 */
@Component
@ConditionalOnProperty(name = "app.routing.provider", havingValue = "local", matchIfMissing = true)
public class LocalGraphRoutingProvider implements RoutingProvider {

    private final RoadNodeRepository nodeRepository;
    private final RoadEdgeRepository edgeRepository;
    private final ShortestPathRouter router = new ShortestPathRouter();
    private final double trafficFactor;

    private volatile RoutingGraph cachedGraph;

    public LocalGraphRoutingProvider(
            RoadNodeRepository nodeRepository,
            RoadEdgeRepository edgeRepository,
            @Value("${app.routing.traffic-factor:1.0}") double trafficFactor) {
        if (!Double.isFinite(trafficFactor) || trafficFactor <= 0) {
            throw new IllegalArgumentException("Traffic factor must be a positive number");
        }
        this.nodeRepository = nodeRepository;
        this.edgeRepository = edgeRepository;
        this.trafficFactor = trafficFactor;
    }

    @Override
    public String getName() {
        return "LOCAL_GRAPH";
    }

    @Override
    public RouteResult route(RoutePoint origin, RoutePoint destination, RoutePreference preference) {
        RoutePreference effectivePreference = preference == null
                ? RoutePreference.SHORTEST_DISTANCE
                : preference;
        RoutingGraph graph = graph();
        RoutingGraph.Node snappedOrigin = graph.nearestNode(origin);
        RoutingGraph.Node snappedDestination = graph.nearestNode(destination);

        ShortestPathRouter.PathResult path = router.findPath(
                graph, snappedOrigin.id(), snappedDestination.id(), effectivePreference);
        List<RouteLeg> legs = buildLegs(graph, path);

        return new RouteResult(
                origin,
                destination,
                toPoint(snappedOrigin),
                toPoint(snappedDestination),
                effectivePreference,
                getName(),
                legs,
                path.nodeIds().stream().map(nodeId -> toPoint(graph.node(nodeId))).toList(),
                path.distanceMeters(),
                path.durationSeconds() * trafficFactor);
    }

    /** Drops the cached graph so the next request reloads nodes and edges from the database. */
    public void invalidateNetworkCache() {
        cachedGraph = null;
    }

    private RoutingGraph graph() {
        RoutingGraph graph = cachedGraph;
        if (graph == null) {
            synchronized (this) {
                graph = cachedGraph;
                if (graph == null) {
                    graph = loadGraph();
                    cachedGraph = graph;
                }
            }
        }
        return graph;
    }

    private RoutingGraph loadGraph() {
        List<RoutingGraph.Node> nodes = nodeRepository.findAll().stream()
                .map(node -> new RoutingGraph.Node(
                        node.getId(), node.getName(), node.getLatitude(), node.getLongitude()))
                .toList();
        if (nodes.isEmpty()) {
            throw new IllegalStateException(
                    "The road network is empty. Seed or create road nodes and edges before routing.");
        }
        List<RoutingGraph.EdgeSpec> edges = edgeRepository.findAll().stream()
                .map(edge -> new RoutingGraph.EdgeSpec(
                        edge.getFromNode().getId(),
                        edge.getToNode().getId(),
                        edge.getDistanceMeters(),
                        edge.getSpeedKph(),
                        edge.getRoadName(),
                        edge.isBidirectional()))
                .toList();
        return new RoutingGraph(nodes, edges);
    }

    private List<RouteLeg> buildLegs(RoutingGraph graph, ShortestPathRouter.PathResult path) {
        List<RouteLeg> legs = new ArrayList<>();
        List<RoutingGraph.Edge> edges = path.edges();
        int index = 0;
        while (index < edges.size()) {
            RoutingGraph.Edge first = edges.get(index);
            String roadName = roadName(first);
            long fromNodeId = first.fromNodeId();
            double distanceMeters = 0;
            double durationSeconds = 0;
            int cursor = index;
            while (cursor < edges.size() && roadName(edges.get(cursor)).equals(roadName)) {
                RoutingGraph.Edge edge = edges.get(cursor);
                distanceMeters += edge.distanceMeters();
                durationSeconds += ShortestPathRouter.travelSeconds(edge);
                cursor++;
            }
            long toNodeId = edges.get(cursor - 1).toNodeId();
            RoutePoint from = toPoint(graph.node(fromNodeId));
            RoutePoint to = toPoint(graph.node(toNodeId));
            RouteLeg previous = legs.isEmpty() ? null : legs.get(legs.size() - 1);
            legs.add(new RouteLeg(
                    legs.size() + 1,
                    instruction(previous, from, to, roadName),
                    roadName,
                    from,
                    to,
                    distanceMeters,
                    durationSeconds * trafficFactor));
            index = cursor;
        }
        return legs;
    }

    private String instruction(RouteLeg previous, RoutePoint from, RoutePoint to, String roadName) {
        double bearing = GeoUtils.initialBearingDegrees(
                from.latitude(), from.longitude(), to.latitude(), to.longitude());
        if (previous == null) {
            return "Head " + GeoUtils.compassDirection(bearing) + " on " + roadName;
        }
        double previousBearing = GeoUtils.initialBearingDegrees(
                previous.from().latitude(), previous.from().longitude(),
                previous.to().latitude(), previous.to().longitude());
        double turn = GeoUtils.turnDegrees(previousBearing, bearing);
        double magnitude = Math.abs(turn);
        String maneuver;
        if (magnitude < 20) {
            maneuver = "Continue";
        } else if (magnitude < 60) {
            maneuver = turn > 0 ? "Bear right" : "Bear left";
        } else if (magnitude < 135) {
            maneuver = turn > 0 ? "Turn right" : "Turn left";
        } else {
            maneuver = "Make a U-turn";
        }
        return maneuver + " onto " + roadName;
    }

    private String roadName(RoutingGraph.Edge edge) {
        String name = edge.roadName();
        return name == null || name.isBlank() ? "Unnamed road" : name.trim();
    }

    private RoutePoint toPoint(RoutingGraph.Node node) {
        return new RoutePoint(node.latitude(), node.longitude());
    }
}
