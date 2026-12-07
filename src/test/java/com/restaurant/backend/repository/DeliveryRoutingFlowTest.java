package com.restaurant.backend.repository;

import com.restaurant.backend.dto.DeliveryRequest;
import com.restaurant.backend.dto.DeliveryResponse;
import com.restaurant.backend.dto.DeliveryStatusRequest;
import com.restaurant.backend.entity.Delivery;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.RoadEdge;
import com.restaurant.backend.entity.RoadNode;
import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.service.DeliveryService;
import com.restaurant.backend.service.routing.RouteLeg;
import com.restaurant.backend.service.routing.RoutePoint;
import com.restaurant.backend.service.routing.RouteResult;
import com.restaurant.backend.service.routing.RoutingProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class DeliveryRoutingFlowTest {

    @Autowired
    private DeliveryService deliveryService;
    @Autowired
    private DeliveryRepository deliveryRepository;
    @Autowired
    private RestaurantRepository restaurantRepository;
    @Autowired
    private RoutingProvider routingProvider;
    @Autowired
    private RoadNodeRepository roadNodeRepository;
    @Autowired
    private RoadEdgeRepository roadEdgeRepository;

    @Test
    void persistsDeliveryWithRouteSnapshotAndDispatchesIt() {
        Restaurant restaurant = new Restaurant();
        restaurant.setName("Delivery routing test " + UUID.randomUUID());
        restaurant.setLatitude(12.9716);
        restaurant.setLongitude(77.5946);
        restaurant = restaurantRepository.saveAndFlush(restaurant);

        DeliveryResponse created = deliveryService.createDelivery(new DeliveryRequest(
                null, restaurant.getId(), "42 Integration Avenue", 12.9782, 77.6012,
                RoutePreference.FASTEST_TIME, "Ravi", "9999999999"));

        assertNotNull(created.id());
        assertEquals("LOCAL_GRAPH", created.routingProvider());
        assertTrue(created.plannedDistanceMeters() > 0);
        assertTrue(created.estimatedDurationSeconds() > 0);
        assertFalse(created.geometry().isEmpty());
        assertEquals("ASSIGNED", created.status());

        Delivery stored = deliveryRepository.findById(created.id()).orElseThrow();
        assertEquals(created.plannedDistanceMeters(), stored.getPlannedDistanceMeters(), 0.001);
        assertEquals(created.geometry().size(), stored.getRouteGeometry().size());

        DeliveryResponse dispatched = deliveryService.updateStatus(
                created.id(), new DeliveryStatusRequest("EN_ROUTE", null, null));
        assertEquals("EN_ROUTE", dispatched.status());
        assertNotNull(dispatched.dispatchedAt());
    }

    @Test
    void plansRouteOverThePersistedRoadNetwork() {
        RouteResult route = routingProvider.route(
                new RoutePoint(12.9716, 77.5946), new RoutePoint(12.9782, 77.6012),
                RoutePreference.SHORTEST_DISTANCE);

        assertEquals("LOCAL_GRAPH", route.provider());
        assertFalse(route.geometry().isEmpty());
        assertFalse(route.legs().isEmpty());
        assertTrue(route.distanceMeters() > 0);
        assertTrue(route.durationSeconds() > 0);
        assertEquals(
                route.legs().stream().mapToDouble(RouteLeg::durationSeconds).sum(),
                route.durationSeconds(),
                0.001);
    }

    @Test
    void filtersTheRoadNetworkByBoundingBox() {
        RoadNode insideA = roadNodeRepository.saveAndFlush(new RoadNode("BBox A", 0.5000, 0.5000));
        RoadNode insideB = roadNodeRepository.saveAndFlush(new RoadNode("BBox B", 0.5010, 0.5010));
        RoadNode outside = roadNodeRepository.saveAndFlush(new RoadNode("BBox Outside", 1.5000, 1.5000));
        RoadEdge edge = roadEdgeRepository.saveAndFlush(
                new RoadEdge(insideA, insideB, 150, 30, "BBox Road", true));

        List<RoadNode> nodes = roadNodeRepository.findWithinBoundingBox(0.49, 0.49, 0.51, 0.51);
        List<RoadEdge> edges = roadEdgeRepository.findWithinBoundingBox(0.49, 0.49, 0.51, 0.51);

        assertTrue(nodes.stream().anyMatch(node -> node.getId().equals(insideA.getId())));
        assertTrue(nodes.stream().anyMatch(node -> node.getId().equals(insideB.getId())));
        assertFalse(nodes.stream().anyMatch(node -> node.getId().equals(outside.getId())));
        assertTrue(edges.stream().anyMatch(candidate -> candidate.getId().equals(edge.getId())));
    }
}
