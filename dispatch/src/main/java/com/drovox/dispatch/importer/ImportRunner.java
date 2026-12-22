package com.drovox.dispatch.importer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.drovox.dispatch.repository.TripRepository;

/**
 * The import step. Runs once when the app starts:
 *  - with the --import argument: always wipes the database and re-imports the JSON files;
 *  - otherwise: imports only if the database is empty (so a fresh clone works with no extra step).
 */
@Component
public class ImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ImportRunner.class);

    private final DataImporter importer;
    private final TripRepository tripRepository;
    private final List<String> dataDirs;
    private final boolean importOnEmptyDb;

    public ImportRunner(DataImporter importer, TripRepository tripRepository,
                        @Value("${app.data-dirs}") List<String> dataDirs,
                        @Value("${app.import.on-empty-db}") boolean importOnEmptyDb) {
        this.importer = importer;
        this.tripRepository = tripRepository;
        this.dataDirs = dataDirs;
        this.importOnEmptyDb = importOnEmptyDb;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean forced = args.containsOption("import");
        boolean emptyDb = tripRepository.count() == 0;
        if (!forced && !(importOnEmptyDb && emptyDb)) {
            return;
        }

        Path dir = findDataDir().orElseThrow(() -> new IllegalStateException(
                "Could not find trips.json in any of " + dataDirs + " (relative to " + Path.of("").toAbsolutePath() + ")"));
        log.info("Importing data from {}", dir.toAbsolutePath());
        log.info("{}", importer.importFrom(dir));
    }

    private Optional<Path> findDataDir() {
        return dataDirs.stream()
                .map(Path::of)
                .filter(p -> Files.isRegularFile(p.resolve("trips.json")))
                .findFirst();
    }
}
