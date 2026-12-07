package com.restaurant.backend.service.routing;

import com.restaurant.backend.entity.RoadEdge;
import com.restaurant.backend.repository.RoadEdgeRepository;
import com.restaurant.backend.repository.RoadNodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OsmRoadNetworkImporterTest {

    @TempDir
    Path tempDir;

    private RoadNodeRepository nodeRepository;
    private RoadEdgeRepository edgeRepository;
    private OsmRoadNetworkImporter importer;

    @BeforeEach
    void setUp() {
        nodeRepository = mock(RoadNodeRepository.class);
        edgeRepository = mock(RoadEdgeRepository.class);
        when(nodeRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(edgeRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        importer = new OsmRoadNetworkImporter(nodeRepository, edgeRepository);
    }

    @Test
    void importsDrivableWaysAndSkipsFootways() throws IOException {
        OsmRoadNetworkImporter.ImportResult result = importer.importFile(sampleOsm(), false);

        assertEquals(3, result.importedWays());
        assertEquals(1, result.skippedWays());
        assertEquals(4, result.importedNodes());
        assertEquals(3, result.importedEdges());

        List<RoadEdge> edges = capturedEdges();
        assertEquals(3, edges.size());
        RoadEdge primary = edges.stream()
                .filter(edge -> "Mahatma Gandhi Road".equals(edge.getRoadName()))
                .findFirst().orElseThrow();
        assertTrue(primary.isBidirectional());
        assertEquals(40.0, primary.getSpeedKph(), 0.001);
        RoadEdge residential = edges.stream()
                .filter(edge -> "Residential Lane".equals(edge.getRoadName()))
                .findFirst().orElseThrow();
        assertFalse(residential.isBidirectional());
        assertEquals(20.0, residential.getSpeedKph(), 0.001);
    }

    @Test
    void reversesOneWayEdgesTaggedMinusOne() throws IOException {
        Path file = tempDir.resolve("reverse.osm");
        Files.writeString(file, """
                <?xml version="1.0" encoding="UTF-8"?>
                <osm version="0.6" generator="test">
                  <node id="1" lat="19.0760" lon="72.8777"/>
                  <node id="2" lat="19.0770" lon="72.8787"/>
                  <way id="200">
                    <nd ref="1"/>
                    <nd ref="2"/>
                    <tag k="highway" v="residential"/>
                    <tag k="oneway" v="-1"/>
                  </way>
                </osm>
                """);

        importer.importFile(file, false);

        RoadEdge edge = capturedEdges().get(0);
        assertEquals("OSM node 2", edge.getFromNode().getName());
        assertEquals("OSM node 1", edge.getToNode().getName());
        assertFalse(edge.isBidirectional());
    }

    @Test
    void clearsTheExistingNetworkWhenReplaceIsRequested() throws IOException {
        importer.importFile(sampleOsm(), true);

        verify(edgeRepository).deleteAllInBatch();
        verify(nodeRepository).deleteAllInBatch();
    }

    @Test
    void parsesOsmMaxSpeedValues() {
        assertEquals(50.0, OsmRoadNetworkImporter.parseMaxSpeedKph("50"), 0.001);
        assertEquals(50.0, OsmRoadNetworkImporter.parseMaxSpeedKph("50 km/h"), 0.001);
        assertEquals(48.28, OsmRoadNetworkImporter.parseMaxSpeedKph("30 mph"), 0.01);
        assertEquals(5.0, OsmRoadNetworkImporter.parseMaxSpeedKph("walk"), 0.001);
        assertNull(OsmRoadNetworkImporter.parseMaxSpeedKph("none"));
        assertNull(OsmRoadNetworkImporter.parseMaxSpeedKph("signals"));
        assertNull(OsmRoadNetworkImporter.parseMaxSpeedKph(null));
    }

    @SuppressWarnings("unchecked")
    private List<RoadEdge> capturedEdges() {
        ArgumentCaptor<List<RoadEdge>> captor = ArgumentCaptor.forClass(List.class);
        verify(edgeRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    private Path sampleOsm() throws IOException {
        Path file = tempDir.resolve("mumbai-sample.osm");
        Files.writeString(file, """
                <?xml version="1.0" encoding="UTF-8"?>
                <osm version="0.6" generator="test">
                  <node id="1" lat="19.0760" lon="72.8777"/>
                  <node id="2" lat="19.0770" lon="72.8787"/>
                  <node id="3" lat="19.0780" lon="72.8797"/>
                  <node id="4" lat="19.0790" lon="72.8807"/>
                  <way id="100">
                    <nd ref="1"/>
                    <nd ref="2"/>
                    <nd ref="3"/>
                    <tag k="highway" v="primary"/>
                    <tag k="name" v="Mahatma Gandhi Road"/>
                    <tag k="maxspeed" v="40"/>
                  </way>
                  <way id="101">
                    <nd ref="3"/>
                    <nd ref="4"/>
                    <tag k="highway" v="residential"/>
                    <tag k="name" v="Residential Lane"/>
                    <tag k="oneway" v="yes"/>
                  </way>
                  <way id="102">
                    <nd ref="1"/>
                    <nd ref="4"/>
                    <tag k="highway" v="footway"/>
                  </way>
                  <way id="103">
                    <nd ref="1"/>
                    <nd ref="999"/>
                    <tag k="highway" v="service"/>
                  </way>
                </osm>
                """);
        return file;
    }
}
