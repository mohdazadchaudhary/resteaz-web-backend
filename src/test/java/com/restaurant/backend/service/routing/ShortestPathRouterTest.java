package com.restaurant.backend.service.routing;

import com.restaurant.backend.entity.RoutePreference;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShortestPathRouterTest {

    private final ShortestPathRouter router = new ShortestPathRouter();

    @Test
    void shortestDistancePrefersTheShorterButSlowerRoad() {
        ShortestPathRouter.PathResult path = router.findPath(
                twoRouteGraph(), 1L, 4L, RoutePreference.SHORTEST_DISTANCE);

        assertEquals(List.of(1L, 2L, 4L), path.nodeIds());
        assertEquals(1_000.0, path.distanceMeters(), 0.001);
        assertEquals(720.0, path.durationSeconds(), 0.001);
    }

    @Test
    void fastestTimePrefersTheLongerButFasterRoad() {
        ShortestPathRouter.PathResult path = router.findPath(
                twoRouteGraph(), 1L, 4L, RoutePreference.FASTEST_TIME);

        assertEquals(List.of(1L, 3L, 4L), path.nodeIds());
        assertEquals(1_600.0, path.distanceMeters(), 0.001);
        assertEquals(96.0, path.durationSeconds(), 0.001);
    }

    @Test
    void throwsWhenDestinationIsUnreachable() {
        assertThrows(RouteNotFoundException.class,
                () -> router.findPath(twoRouteGraph(), 1L, 5L, RoutePreference.SHORTEST_DISTANCE));
    }

    @Test
    void respectsOneWayRoads() {
        RoutingGraph graph = new RoutingGraph(
                List.of(
                        new RoutingGraph.Node(1L, "One", 12.9000, 77.5000),
                        new RoutingGraph.Node(2L, "Two", 12.9000, 77.5100)),
                List.of(new RoutingGraph.EdgeSpec(1L, 2L, 900.0, 30.0, "One Way Street", false)));

        assertEquals(List.of(1L, 2L),
                router.findPath(graph, 1L, 2L, RoutePreference.SHORTEST_DISTANCE).nodeIds());
        assertThrows(RouteNotFoundException.class,
                () -> router.findPath(graph, 2L, 1L, RoutePreference.SHORTEST_DISTANCE));
    }

    @Test
    void sameNodeReturnsAnEmptyPath() {
        ShortestPathRouter.PathResult path = router.findPath(
                twoRouteGraph(), 2L, 2L, RoutePreference.SHORTEST_DISTANCE);

        assertEquals(List.of(2L), path.nodeIds());
        assertTrue(path.edges().isEmpty());
        assertEquals(0.0, path.distanceMeters(), 0.001);
        assertEquals(0.0, path.durationSeconds(), 0.001);
    }

    @Test
    void snapsToTheNearestJunction() {
        RoutingGraph graph = twoRouteGraph();

        RoutingGraph.Node nearest = graph.nearestNode(new RoutePoint(12.9101, 77.5002));

        assertEquals(3L, nearest.id());
    }

    @Test
    void rejectsEdgesThatReferenceUnknownNodes() {
        assertThrows(IllegalArgumentException.class, () -> new RoutingGraph(
                List.of(new RoutingGraph.Node(1L, "One", 12.9000, 77.5000)),
                List.of(new RoutingGraph.EdgeSpec(1L, 99L, 500.0, 30.0, "Ghost Road", true))));
    }

    /**
     * A - B - D is 1 km on a 5 km/h street (12 minutes), A - C - D is 1.6 km on
     * a 60 km/h avenue (96 seconds).
     */
    private RoutingGraph twoRouteGraph() {
        return new RoutingGraph(
                List.of(
                        new RoutingGraph.Node(1L, "A", 12.9000, 77.5000),
                        new RoutingGraph.Node(2L, "B", 12.9000, 77.5100),
                        new RoutingGraph.Node(3L, "C", 12.9100, 77.5000),
                        new RoutingGraph.Node(4L, "D", 12.9100, 77.5100),
                        new RoutingGraph.Node(5L, "Island", 12.9500, 77.5500)),
                List.of(
                        new RoutingGraph.EdgeSpec(1L, 2L, 500.0, 5.0, "Slow Street", true),
                        new RoutingGraph.EdgeSpec(2L, 4L, 500.0, 5.0, "Slow Street", true),
                        new RoutingGraph.EdgeSpec(1L, 3L, 800.0, 60.0, "Fast Avenue", true),
                        new RoutingGraph.EdgeSpec(3L, 4L, 800.0, 60.0, "Fast Avenue", true)));
    }
}
