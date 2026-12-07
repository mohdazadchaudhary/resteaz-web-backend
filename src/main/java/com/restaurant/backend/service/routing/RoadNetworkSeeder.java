package com.restaurant.backend.service.routing;

import com.restaurant.backend.entity.RoadEdge;
import com.restaurant.backend.entity.RoadNode;
import com.restaurant.backend.repository.RoadEdgeRepository;
import com.restaurant.backend.repository.RoadNodeRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Seeds a small demo road network so routing works out of the box. Set
 * app.routing.seed-demo-network=false (ROUTING_SEED_DEMO_NETWORK) to disable it,
 * or clear the road_nodes table to let it run again.
 */
@Component
@ConditionalOnProperty(name = "app.routing.seed-demo-network", havingValue = "true", matchIfMissing = true)
public class RoadNetworkSeeder implements ApplicationRunner {

    private static final double CENTER_LATITUDE = 12.9716;
    private static final double CENTER_LONGITUDE = 77.5946;
    private static final int GRID_SIZE = 4;
    private static final double LATITUDE_STEP = 0.0045;
    private static final double LONGITUDE_STEP = 0.0046;
    private static final String[] AVENUES = {"West Ring", "Gandhi Street", "MG Road", "East Ring"};
    private static final String[] STREETS = {"South Ring", "Market Street", "Central Boulevard", "North Ring"};

    private final RoadNodeRepository nodeRepository;
    private final RoadEdgeRepository edgeRepository;
    private final String osmImportFile;

    public RoadNetworkSeeder(RoadNodeRepository nodeRepository, RoadEdgeRepository edgeRepository,
                             @Value("${app.routing.osm-import-file:}") String osmImportFile) {
        this.nodeRepository = nodeRepository;
        this.edgeRepository = edgeRepository;
        this.osmImportFile = osmImportFile;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (osmImportFile != null && !osmImportFile.isBlank()) {
            return; // a real OSM extract is configured; never mix it with demo data
        }
        if (nodeRepository.count() > 0) {
            return;
        }

        RoadNode[][] grid = new RoadNode[GRID_SIZE][GRID_SIZE];
        for (int row = 0; row < GRID_SIZE; row++) {
            for (int column = 0; column < GRID_SIZE; column++) {
                double latitude = CENTER_LATITUDE + (row - (GRID_SIZE - 1) / 2.0) * LATITUDE_STEP;
                double longitude = CENTER_LONGITUDE + (column - (GRID_SIZE - 1) / 2.0) * LONGITUDE_STEP;
                grid[row][column] = new RoadNode(
                        AVENUES[column] + " & " + STREETS[row], latitude, longitude);
            }
        }
        List<RoadNode> savedNodes = nodeRepository.saveAll(List.of(
                grid[0][0], grid[0][1], grid[0][2], grid[0][3],
                grid[1][0], grid[1][1], grid[1][2], grid[1][3],
                grid[2][0], grid[2][1], grid[2][2], grid[2][3],
                grid[3][0], grid[3][1], grid[3][2], grid[3][3]));
        for (int row = 0; row < GRID_SIZE; row++) {
            for (int column = 0; column < GRID_SIZE; column++) {
                grid[row][column] = savedNodes.get(row * GRID_SIZE + column);
            }
        }

        List<RoadEdge> edges = new ArrayList<>();
        for (int row = 0; row < GRID_SIZE; row++) {
            double speed = switch (row) {
                case 1 -> 18; // Market Street is narrow and slow
                case 2 -> 45; // Central Boulevard is the main artery
                default -> 28;
            };
            for (int column = 0; column < GRID_SIZE - 1; column++) {
                edges.add(edge(grid[row][column], grid[row][column + 1],
                        STREETS[row], speed, true));
            }
        }
        for (int column = 0; column < GRID_SIZE; column++) {
            double speed = switch (column) {
                case 1 -> 20; // Gandhi Street is congested
                case 2 -> 45; // MG Road is the main artery
                default -> 28;
            };
            for (int row = 0; row < GRID_SIZE - 1; row++) {
                edges.add(edge(grid[row][column], grid[row + 1][column],
                        AVENUES[column], speed, true));
            }
        }
        edgeRepository.saveAll(edges);
    }

    private RoadEdge edge(RoadNode from, RoadNode to, String roadName, double speedKph,
                          boolean bidirectional) {
        double distance = GeoUtils.haversineMeters(
                from.getLatitude(), from.getLongitude(), to.getLatitude(), to.getLongitude());
        return new RoadEdge(from, to, distance, speedKph, roadName, bidirectional);
    }
}
