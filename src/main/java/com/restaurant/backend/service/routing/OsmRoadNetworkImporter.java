package com.restaurant.backend.service.routing;

import com.restaurant.backend.entity.RoadEdge;
import com.restaurant.backend.entity.RoadNode;
import com.restaurant.backend.repository.RoadEdgeRepository;
import com.restaurant.backend.repository.RoadNodeRepository;
import org.openstreetmap.osmosis.core.container.v0_6.EntityContainer;
import org.openstreetmap.osmosis.core.domain.v0_6.Entity;
import org.openstreetmap.osmosis.core.domain.v0_6.Node;
import org.openstreetmap.osmosis.core.domain.v0_6.Tag;
import org.openstreetmap.osmosis.core.domain.v0_6.Way;
import org.openstreetmap.osmosis.core.domain.v0_6.WayNode;
import org.openstreetmap.osmosis.core.task.v0_6.Sink;
import org.openstreetmap.osmosis.pbf2.v0_6.PbfReader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Imports a drivable road network from an OpenStreetMap {@code .osm} XML
 * extract (for example a Mumbai or Maharashtra extract). Only highways usable
 * by motor vehicles are imported; footways, cycleways, steps and similar ways
 * are skipped. Speeds come from {@code maxspeed} when present, otherwise from
 * per-highway-type defaults, and {@code oneway}/{@code junction=roundabout} tags
 * are honored.
 *
 * <p>The parser is a streaming StAX reader from the JDK, so no extra OSM
 * dependency is required. OSM PBF files must be converted to XML first (for
 * example with osmium: {@code osmium cat mumbai.osm.pbf -o mumbai.osm}).</p>
 */
@Service
public class OsmRoadNetworkImporter {

    private static final int SAVE_BATCH_SIZE = 500;

    private static final Map<String, Double> DEFAULT_SPEEDS_KPH = Map.ofEntries(
            Map.entry("motorway", 80.0), Map.entry("motorway_link", 50.0),
            Map.entry("trunk", 60.0), Map.entry("trunk_link", 40.0),
            Map.entry("primary", 50.0), Map.entry("primary_link", 35.0),
            Map.entry("secondary", 40.0), Map.entry("secondary_link", 30.0),
            Map.entry("tertiary", 30.0), Map.entry("tertiary_link", 25.0),
            Map.entry("unclassified", 25.0), Map.entry("residential", 20.0),
            Map.entry("living_street", 10.0), Map.entry("service", 15.0),
            Map.entry("road", 20.0));

    private final RoadNodeRepository nodeRepository;
    private final RoadEdgeRepository edgeRepository;

    public OsmRoadNetworkImporter(RoadNodeRepository nodeRepository,
                                  RoadEdgeRepository edgeRepository) {
        this.nodeRepository = nodeRepository;
        this.edgeRepository = edgeRepository;
    }

    /**
     * Reads the extract and stores its drivable roads. When {@code replace} is
     * true the existing road network is deleted first.
     */
    @Transactional
    public ImportResult importFile(Path file, boolean replace) {
        if (file == null || !Files.isRegularFile(file)) {
            throw new IllegalArgumentException("OSM file not found: " + file);
        }
        if (replace) {
            edgeRepository.deleteAllInBatch();
            nodeRepository.deleteAllInBatch();
        }

        ParsedOsm parsed = parse(file);
        if (parsed.ways().isEmpty()) {
            throw new IllegalArgumentException(
                    "No drivable OSM ways found in " + file + ". Expected highway tags such as primary, secondary, residential or service.");
        }

        Map<Long, RoadNode> nodes = new LinkedHashMap<>();
        for (OsmWay way : parsed.ways()) {
            for (Long ref : way.nodeRefs()) {
                if (nodes.containsKey(ref)) {
                    continue;
                }
                double[] coordinate = parsed.coordinates().get(ref);
                if (coordinate != null) {
                    nodes.put(ref, new RoadNode("OSM node " + ref, coordinate[0], coordinate[1]));
                }
            }
        }
        saveNodes(nodes.values());
        parsed.coordinates().clear();

        int importedEdges = 0;
        List<RoadEdge> batch = new ArrayList<>();
        for (OsmWay way : parsed.ways()) {
            List<Long> refs = way.oneWayReverse() ? reversed(way.nodeRefs()) : way.nodeRefs();
            boolean bidirectional = !way.oneWayForward() && !way.oneWayReverse();
            for (int index = 0; index + 1 < refs.size(); index++) {
                RoadNode from = nodes.get(refs.get(index));
                RoadNode to = nodes.get(refs.get(index + 1));
                if (from == null || to == null || from == to) {
                    continue;
                }
                double distanceMeters = GeoUtils.haversineMeters(
                        from.getLatitude(), from.getLongitude(), to.getLatitude(), to.getLongitude());
                if (distanceMeters <= 0) {
                    continue;
                }
                batch.add(new RoadEdge(from, to, distanceMeters, way.speedKph(), way.name(), bidirectional));
                if (batch.size() >= SAVE_BATCH_SIZE) {
                    edgeRepository.saveAll(batch);
                    importedEdges += batch.size();
                    batch.clear();
                }
            }
        }
        if (!batch.isEmpty()) {
            edgeRepository.saveAll(batch);
            importedEdges += batch.size();
        }

        return new ImportResult(parsed.ways().size(), parsed.skippedWays(), nodes.size(), importedEdges);
    }

    private void saveNodes(Collection<RoadNode> nodes) {
        List<RoadNode> batch = new ArrayList<>();
        for (RoadNode node : nodes) {
            batch.add(node);
            if (batch.size() >= SAVE_BATCH_SIZE) {
                nodeRepository.saveAll(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            nodeRepository.saveAll(batch);
        }
    }

    private ParsedOsm parse(Path file) {
        String name = file.getFileName() == null
                ? ""
                : file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".pbf") ? parsePbf(file) : parseXml(file);
    }

    /**
     * Streaming OSM PBF read through Osmosis. Entities are mapped with the same
     * rules as the XML path.
     */
    private ParsedOsm parsePbf(Path file) {
        Map<Long, double[]> coordinates = new HashMap<>();
        List<OsmWay> ways = new ArrayList<>();
        int[] skippedWays = {0};
        PbfReader reader = new PbfReader(file.toFile(), 1);
        reader.setSink(new Sink() {
            @Override
            public void initialize(Map<String, Object> metaData) {
                // no metadata needed
            }

            @Override
            public void process(EntityContainer entityContainer) {
                acceptEntity(entityContainer.getEntity(), coordinates, ways, skippedWays);
            }

            @Override
            public void complete() {
                // no-op
            }

            @Override
            public void close() {
                // no-op
            }
        });
        try {
            reader.run();
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException(
                    "Could not read OSM PBF file " + file + ": " + exception.getMessage(), exception);
        }
        return new ParsedOsm(coordinates, ways, skippedWays[0]);
    }

    /** Maps one OSM entity into the shared import model (used by XML and PBF). */
    void acceptEntity(Entity entity, Map<Long, double[]> coordinates,
                      List<OsmWay> ways, int[] skippedWays) {
        if (entity instanceof Node node) {
            coordinates.put(node.getId(), new double[]{node.getLatitude(), node.getLongitude()});
        } else if (entity instanceof Way way) {
            List<Long> refs = new ArrayList<>();
            for (WayNode wayNode : way.getWayNodes()) {
                refs.add(wayNode.getNodeId());
            }
            Map<String, String> tags = new HashMap<>();
            for (Tag tag : way.getTags()) {
                tags.put(tag.getKey(), tag.getValue());
            }
            OsmWay parsed = toOsmWay(way.getId(), refs, tags);
            if (parsed == null) {
                skippedWays[0]++;
            } else {
                ways.add(parsed);
            }
        }
    }

    private ParsedOsm parseXml(Path file) {
        Map<Long, double[]> coordinates = new HashMap<>();
        List<OsmWay> ways = new ArrayList<>();
        int skippedWays = 0;
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);

        try (InputStream input = Files.newInputStream(file)) {
            XMLStreamReader reader = factory.createXMLStreamReader(input);
            try {
                List<Long> nodeRefs = null;
                Map<String, String> tags = null;
                long wayId = 0;
                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.START_ELEMENT) {
                        switch (reader.getLocalName()) {
                            case "node" -> coordinates.put(
                                    Long.parseLong(requiredAttribute(reader, "id")),
                                    new double[]{
                                            Double.parseDouble(requiredAttribute(reader, "lat")),
                                            Double.parseDouble(requiredAttribute(reader, "lon"))});
                            case "way" -> {
                                wayId = Long.parseLong(requiredAttribute(reader, "id"));
                                nodeRefs = new ArrayList<>();
                                tags = new HashMap<>();
                            }
                            case "nd" -> {
                                if (nodeRefs != null) {
                                    nodeRefs.add(Long.parseLong(requiredAttribute(reader, "ref")));
                                }
                            }
                            case "tag" -> {
                                if (tags != null) {
                                    tags.put(requiredAttribute(reader, "k"), requiredAttribute(reader, "v"));
                                }
                            }
                            default -> {
                                // relations, bounds and metadata are not needed
                            }
                        }
                    } else if (event == XMLStreamConstants.END_ELEMENT
                            && "way".equals(reader.getLocalName()) && nodeRefs != null) {
                        OsmWay way = toOsmWay(wayId, nodeRefs, tags);
                        if (way == null) {
                            skippedWays++;
                        } else {
                            ways.add(way);
                        }
                        nodeRefs = null;
                        tags = null;
                    }
                }
            } finally {
                reader.close();
            }
        } catch (IOException | XMLStreamException e) {
            throw new IllegalArgumentException(
                    "Could not read OSM file " + file + ": " + e.getMessage(), e);
        }
        return new ParsedOsm(coordinates, ways, skippedWays);
    }

    private OsmWay toOsmWay(long wayId, List<Long> nodeRefs, Map<String, String> tags) {
        String highway = tags.get("highway");
        if (highway == null || !DEFAULT_SPEEDS_KPH.containsKey(highway) || nodeRefs.size() < 2) {
            return null;
        }
        String access = tags.getOrDefault("access", "").toLowerCase(Locale.ROOT);
        if (("no".equals(access) || "private".equals(access))
                && !"yes".equalsIgnoreCase(tags.get("motor_vehicle"))) {
            return null;
        }

        String name = tags.get("name");
        if (name == null || name.isBlank()) {
            name = tags.get("ref");
        }
        if (name == null || name.isBlank()) {
            name = "OSM way " + wayId;
        }

        Double maxSpeed = parseMaxSpeedKph(tags.get("maxspeed"));
        double speedKph = maxSpeed != null ? maxSpeed : DEFAULT_SPEEDS_KPH.get(highway);

        String oneway = tags.getOrDefault("oneway", "").toLowerCase(Locale.ROOT);
        boolean roundabout = "roundabout".equalsIgnoreCase(tags.get("junction"))
                || "circular".equalsIgnoreCase(tags.get("junction"));
        boolean oneWayForward = roundabout
                || "yes".equals(oneway) || "true".equals(oneway) || "1".equals(oneway);
        boolean oneWayReverse = "-1".equals(oneway) || "reverse".equals(oneway);
        if (oneWayReverse) {
            oneWayForward = false;
        }

        return new OsmWay(name.trim(), speedKph, oneWayForward, oneWayReverse, List.copyOf(nodeRefs));
    }

    /**
     * Parses common OSM maxspeed values ("50", "50 km/h", "30 mph", "walk").
     * Returns null for unknown or non-numeric values such as "signals" or
     * "none" so the highway default is used instead.
     */
    static Double parseMaxSpeedKph(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("walk")) {
            return 5.0;
        }
        String first = normalized.split(";")[0].trim();
        boolean milesPerHour = first.contains("mph");
        String number = first.replaceAll("[^0-9.]", "");
        if (number.isBlank()) {
            return null;
        }
        try {
            double parsed = Double.parseDouble(number);
            double speedKph = milesPerHour ? parsed * 1.609344 : parsed;
            return speedKph > 0 && speedKph <= 300 ? speedKph : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String requiredAttribute(XMLStreamReader reader, String name) {
        String value = reader.getAttributeValue(null, name);
        if (value == null) {
            throw new IllegalArgumentException(
                    "OSM element <" + reader.getLocalName() + "> is missing attribute '" + name + "'");
        }
        return value;
    }

    private static List<Long> reversed(List<Long> values) {
        List<Long> copy = new ArrayList<>(values);
        Collections.reverse(copy);
        return copy;
    }

    public record ImportResult(int importedWays, int skippedWays, int importedNodes, int importedEdges) {
    }

    record OsmWay(String name, double speedKph, boolean oneWayForward,
                          boolean oneWayReverse, List<Long> nodeRefs) {
    }

    private record ParsedOsm(Map<Long, double[]> coordinates, List<OsmWay> ways, int skippedWays) {
    }
}
