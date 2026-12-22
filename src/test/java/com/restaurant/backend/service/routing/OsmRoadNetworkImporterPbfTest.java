package com.restaurant.backend.service.routing;

import com.restaurant.backend.repository.RoadEdgeRepository;
import com.restaurant.backend.repository.RoadNodeRepository;
import org.junit.jupiter.api.Test;
import org.openstreetmap.osmosis.core.domain.v0_6.Node;
import org.openstreetmap.osmosis.core.domain.v0_6.OsmUser;
import org.openstreetmap.osmosis.core.domain.v0_6.Tag;
import org.openstreetmap.osmosis.core.domain.v0_6.Way;
import org.openstreetmap.osmosis.core.domain.v0_6.WayNode;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class OsmRoadNetworkImporterPbfTest {

    @Test
    void mapsOsmosisNodesAndDrivableWaysIntoTheImportModel() {
        OsmRoadNetworkImporter importer = new OsmRoadNetworkImporter(
                mock(RoadNodeRepository.class), mock(RoadEdgeRepository.class));
        Map<Long, double[]> coordinates = new HashMap<>();
        List<OsmRoadNetworkImporter.OsmWay> ways = new ArrayList<>();
        int[] skippedWays = {0};
        Date timestamp = new Date();

        importer.acceptEntity(new Node(1L, 1, timestamp, OsmUser.NONE, 0L, 12.97, 77.59),
                coordinates, ways, skippedWays);
        importer.acceptEntity(new Node(2L, 1, timestamp, OsmUser.NONE, 0L, 12.98, 77.60),
                coordinates, ways, skippedWays);
        assertEquals(2, coordinates.size());

        Way primary = new Way(100L, 1, timestamp, OsmUser.NONE, 0L,
                List.of(new Tag("highway", "primary"), new Tag("name", "MG Road")),
                List.of(new WayNode(1L), new WayNode(2L)));
        importer.acceptEntity(primary, coordinates, ways, skippedWays);
        assertEquals(1, ways.size());
        assertEquals("MG Road", ways.get(0).name());
        assertEquals(50.0, ways.get(0).speedKph(), 0.001);

        Way footway = new Way(101L, 1, timestamp, OsmUser.NONE, 0L,
                List.of(new Tag("highway", "footway")),
                List.of(new WayNode(1L), new WayNode(2L)));
        importer.acceptEntity(footway, coordinates, ways, skippedWays);
        assertEquals(1, ways.size());
        assertEquals(1, skippedWays[0]);
    }
}
