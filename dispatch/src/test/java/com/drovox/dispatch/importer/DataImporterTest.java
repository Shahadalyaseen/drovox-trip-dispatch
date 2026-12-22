package com.drovox.dispatch.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.drovox.dispatch.model.Trip;
import com.drovox.dispatch.model.TripStatus;
import com.drovox.dispatch.repository.DriverRepository;
import com.drovox.dispatch.repository.TripRepository;

@SpringBootTest
class DataImporterTest {

    @Autowired
    private DataImporter importer;
    @Autowired
    private TripRepository tripRepository;
    @Autowired
    private DriverRepository driverRepository;

    private static Path realDataDir() {
        Path inModule = Path.of("../data"); // tests run from the dispatch/ folder
        return Files.isDirectory(inModule) ? inModule : Path.of("data");
    }

    private Trip trip(String id) {
        return tripRepository.findById(id).orElseThrow();
    }

    @Test
    void importsTheRealFilesAndHandlesEveryDataProblem() {
        ImportReport report = importer.importFrom(realDataDir());

        assertEquals(5, report.getDriversImported());
        assertEquals(13, report.getTripsImported());     // 14 records, one duplicate id dropped
        assertEquals(1, report.getRejected().size());

        // Duplicate T-1006: first record kept, the dispatcher is told about the other one
        assertEquals(Instant.parse("2026-12-15T08:30:00Z"), trip("T-1006").getStartTime());
        assertTrue(trip("T-1006").getImportNote().contains("12:30"));

        // "3" as text -> 3
        assertEquals(3, trip("T-1013").getPassengers());

        // +03:00 and Z formats end up as the same kind of UTC instant
        assertEquals(Instant.parse("2026-12-15T10:00:00Z"), trip("T-1009").getStartTime());

        // Missing drop-off / distance: kept, flagged, no price
        assertNull(trip("T-1008").getDistanceKm());
        assertTrue(trip("T-1008").getImportNote().contains("price cannot be calculated"));

        // Assigned to an inactive driver -> unassigned
        assertEquals(TripStatus.SCHEDULED, trip("T-1012").getStatus());
        assertNull(trip("T-1012").getDriver());

        // Valid assignment kept
        assertEquals("D1", trip("T-1004").getDriver().getId());

        // Start already passed but never started -> flagged, not changed
        assertEquals(TripStatus.SCHEDULED, trip("T-1010").getStatus());
        assertTrue(trip("T-1010").getImportNote().contains("already passed"));
    }

    @Test
    void rejectsBrokenRecordsWithoutCrashing(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("drivers.json"), """
                [
                  {"id": "D1", "name": "Ok", "vehicle": {"type": "sedan", "seats": 4}, "active": true},
                  {"id": "D2", "name": "No seats", "vehicle": {"type": "van"}, "active": true},
                  {"name": "No id", "vehicle": {"type": "van", "seats": 7}, "active": true}
                ]
                """);
        Files.writeString(dir.resolve("trips.json"), """
                [
                  {"id": "T-1", "passenger_name": "Ok", "pickup": "A", "dropoff": "B", "start_time": "2026-12-15T08:00:00Z",
                   "duration_min": 30, "passengers": 1, "distance_km": 5, "status": "scheduled", "driver_id": null},
                  {"id": "T-2", "passenger_name": "Bad date", "pickup": "A", "dropoff": "B", "start_time": "tomorrow",
                   "duration_min": 30, "passengers": 1, "distance_km": 5, "status": "scheduled", "driver_id": null},
                  {"id": "T-3", "passenger_name": "Bad status", "pickup": "A", "dropoff": "B", "start_time": "2026-12-15T08:00:00Z",
                   "duration_min": 30, "passengers": 1, "distance_km": 5, "status": "flying", "driver_id": null},
                  {"id": "T-4", "passenger_name": "Started, no driver", "pickup": "A", "dropoff": "B", "start_time": "2026-12-15T05:00:00Z",
                   "duration_min": 30, "passengers": 1, "distance_km": 5, "status": "in_progress", "driver_id": null},
                  {"id": "T-5", "passenger_name": "Negative passengers", "pickup": "A", "dropoff": "B", "start_time": "2026-12-15T08:00:00Z",
                   "duration_min": 30, "passengers": -2, "distance_km": 5, "status": "scheduled", "driver_id": null}
                ]
                """);

        ImportReport report = importer.importFrom(dir);

        assertEquals(1, report.getDriversImported());
        assertEquals(1, report.getTripsImported());
        assertEquals(6, report.getRejected().size());
        assertEquals(1, tripRepository.count());
    }

    @Test
    void unreadableFileStopsImportAndKeepsExistingData(@TempDir Path dir) throws IOException {
        importer.importFrom(realDataDir());
        long before = tripRepository.count();

        Files.writeString(dir.resolve("drivers.json"), "[]");
        Files.writeString(dir.resolve("trips.json"), "{ this is not json");

        assertThrows(IllegalStateException.class, () -> importer.importFrom(dir));
        assertEquals(before, tripRepository.count());
    }
}
