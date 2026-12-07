package com.restaurant.backend.controller;

import com.restaurant.backend.dto.RoadNetworkResponse;
import com.restaurant.backend.dto.RouteRequest;
import com.restaurant.backend.entity.RoadEdge;
import com.restaurant.backend.entity.RoadNode;
import com.restaurant.backend.repository.RoadEdgeRepository;
import com.restaurant.backend.repository.RoadNodeRepository;
import com.restaurant.backend.service.routing.BoundingBox;
import com.restaurant.backend.service.routing.RouteNotFoundException;
import com.restaurant.backend.service.routing.RoutingProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Map data and standalone route previews for the delivery UI.
 */
@RestController
@RequestMapping("/api/routing")
@CrossOrigin(origins = "*")
public class RoutingController {

    private final RoutingProvider routingProvider;
    private final RoadNodeRepository nodeRepository;
    private final RoadEdgeRepository edgeRepository;

    public RoutingController(RoutingProvider routingProvider,
                             RoadNodeRepository nodeRepository,
                             RoadEdgeRepository edgeRepository) {
        this.routingProvider = routingProvider;
        this.nodeRepository = nodeRepository;
        this.edgeRepository = edgeRepository;
    }

    @PostMapping("/route")
    public ResponseEntity<?> planRoute(@RequestBody(required = false) RouteRequest request) {
        try {
            if (request == null) {
                throw new IllegalArgumentException("Route request is required");
            }
            return ResponseEntity.ok(routingProvider.route(
                    request.origin(), request.destination(), request.preferenceOrDefault()));
        } catch (RouteNotFoundException e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(e.getMessage());
        }
    }

    /**
     * Returns the road network for map rendering. Supply all four bounding-box
     * parameters to limit the response to the current map viewport.
     */
    @GetMapping("/network")
    public ResponseEntity<?> getNetwork(
            @RequestParam(required = false) Double minLatitude,
            @RequestParam(required = false) Double minLongitude,
            @RequestParam(required = false) Double maxLatitude,
            @RequestParam(required = false) Double maxLongitude) {
        try {
            BoundingBox box = BoundingBox.ofNullable(
                    minLatitude, minLongitude, maxLatitude, maxLongitude);
            if (box == null) {
                return ResponseEntity.ok(toResponse(nodeRepository.findAll(), edgeRepository.findAll()));
            }
            return ResponseEntity.ok(toResponse(
                    nodeRepository.findWithinBoundingBox(
                            box.minLatitude(), box.minLongitude(), box.maxLatitude(), box.maxLongitude()),
                    edgeRepository.findWithinBoundingBox(
                            box.minLatitude(), box.minLongitude(), box.maxLatitude(), box.maxLongitude())));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    private RoadNetworkResponse toResponse(List<RoadNode> nodes, List<RoadEdge> edges) {
        List<RoadNetworkResponse.Node> nodeResponses = nodes.stream()
                .map(node -> new RoadNetworkResponse.Node(
                        node.getId(), node.getName(), node.getLatitude(), node.getLongitude()))
                .toList();
        List<RoadNetworkResponse.Edge> edgeResponses = edges.stream()
                .map(edge -> new RoadNetworkResponse.Edge(
                        edge.getId(),
                        edge.getFromNode().getId(),
                        edge.getToNode().getId(),
                        edge.getRoadName(),
                        edge.getDistanceMeters(),
                        edge.getSpeedKph(),
                        edge.isBidirectional()))
                .toList();
        return new RoadNetworkResponse(nodeResponses, edgeResponses);
    }
}
