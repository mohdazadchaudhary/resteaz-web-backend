package com.restaurant.backend.service.routing;

import com.restaurant.backend.repository.RoadNodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/**
 * Imports an OpenStreetMap extract at startup when app.routing.osm-import-file
 * (OSM_IMPORT_FILE) is set. Existing network data is kept unless
 * app.routing.osm-import-replace (OSM_IMPORT_REPLACE) is true.
 */
@Component
public class OsmImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(OsmImportRunner.class);

    private final OsmRoadNetworkImporter importer;
    private final RoadNodeRepository nodeRepository;
    private final String osmImportFile;
    private final boolean replace;

    public OsmImportRunner(
            OsmRoadNetworkImporter importer,
            RoadNodeRepository nodeRepository,
            @Value("${app.routing.osm-import-file:}") String osmImportFile,
            @Value("${app.routing.osm-import-replace:false}") boolean replace) {
        this.importer = importer;
        this.nodeRepository = nodeRepository;
        this.osmImportFile = osmImportFile;
        this.replace = replace;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (osmImportFile == null || osmImportFile.isBlank()) {
            return;
        }
        if (!replace && nodeRepository.count() > 0) {
            log.info("Road network already contains data; skipping OSM import of {}. "
                    + "Set OSM_IMPORT_REPLACE=true to re-import.", osmImportFile);
            return;
        }
        long startedAt = System.currentTimeMillis();
        OsmRoadNetworkImporter.ImportResult result =
                importer.importFile(Path.of(osmImportFile.trim()), replace);
        log.info("Imported OSM network from {}: {} ways ({} skipped), {} nodes, {} edges in {} ms",
                osmImportFile, result.importedWays(), result.skippedWays(),
                result.importedNodes(), result.importedEdges(),
                System.currentTimeMillis() - startedAt);
    }
}
