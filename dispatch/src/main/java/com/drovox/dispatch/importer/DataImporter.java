package com.drovox.dispatch.importer;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.drovox.dispatch.config.ClockConfig;
import com.drovox.dispatch.model.Driver;
import com.drovox.dispatch.model.Trip;
import com.drovox.dispatch.model.TripStatus;
import com.drovox.dispatch.repository.DriverRepository;
import com.drovox.dispatch.repository.TripRepository;
import com.drovox.dispatch.service.Eligibility;
import com.drovox.dispatch.service.EligibilityChecker;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Loads data/drivers.json and data/trips.json into the database.
 *
 * Rules of thumb (details in the README):
 *  - Never crash on one bad record: reject it and say why.
 *  - Never save something that breaks a business rule: fix it if the fix is safe and obvious,
 *    otherwise reject it.
 *  - Never fix silently: every change is in the import report and in the trip's import_note,
 *    which the dispatcher sees on the page.
 *  - All or nothing: the whole import is one transaction. If a file cannot be read at all,
 *    the old data stays untouched.
 */
@Service
public class DataImporter {

    private static final DateTimeFormatter RIYADH_HH_MM =
            DateTimeFormatter.ofPattern("HH:mm").withZone(ClockConfig.RIYADH);

    private final DriverRepository driverRepository;
    private final TripRepository tripRepository;
    private final EligibilityChecker eligibilityChecker;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public DataImporter(DriverRepository driverRepository, TripRepository tripRepository,
                        EligibilityChecker eligibilityChecker, ObjectMapper objectMapper, Clock clock) {
        this.driverRepository = driverRepository;
        this.tripRepository = tripRepository;
        this.eligibilityChecker = eligibilityChecker;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public ImportReport importFrom(Path dataDir) {
        // Read both files first. If either is unreadable we stop here, before deleting anything.
        JsonNode driversJson = readArray(dataDir.resolve("drivers.json"));
        JsonNode tripsJson = readArray(dataDir.resolve("trips.json"));

        tripRepository.deleteAllInBatch();
        driverRepository.deleteAllInBatch();

        ImportReport report = new ImportReport();
        Map<String, Driver> drivers = importDrivers(driversJson, report);
        importTrips(tripsJson, drivers, report);
        return report;
    }

    // ---------- drivers ----------

    private Map<String, Driver> importDrivers(JsonNode array, ImportReport report) {
        Map<String, Driver> drivers = new LinkedHashMap<>();
        int index = 0;
        for (JsonNode node : array) {
            index++;
            RecordReader r = new RecordReader(node);
            String id = r.requiredText("id");
            String name = r.requiredText("name");
            RecordReader vehicle = r.child("vehicle");
            String type = vehicle.requiredText("type");
            Integer seats = vehicle.requiredPositiveInt("seats");
            Boolean active = r.requiredBoolean("active");
            r.problems().addAll(vehicle.problems().stream().map(p -> "vehicle " + p).toList());
            r.notes().addAll(vehicle.notes());

            String label = "Driver #" + index + (id != null ? " (" + id + ")" : "");
            if (id != null && drivers.containsKey(id)) {
                report.reject(label + ": duplicate id, kept the first record with this id");
                continue;
            }
            if (!r.isValid()) {
                report.reject(label + ": " + String.join("; ", r.problems()));
                continue;
            }
            r.notes().forEach(n -> report.correct(label + ": " + n));

            Driver driver = driverRepository.save(new Driver(id, name, type, seats, active));
            drivers.put(id, driver);
            report.driverImported();
        }
        return drivers;
    }

    // ---------- trips ----------

    /** A trip read from JSON that passed validation, plus the notes collected while reading it. */
    private record ParsedTrip(Trip trip, String driverId, List<String> notes) {
    }

    private void importTrips(JsonNode array, Map<String, Driver> drivers, ImportReport report) {
        Map<String, ParsedTrip> byId = new LinkedHashMap<>();

        // Pass 1: validate each record on its own.
        int index = 0;
        for (JsonNode node : array) {
            index++;
            ParsedTrip parsed = parseTrip(node, index, report);
            if (parsed == null) {
                continue;
            }
            String id = parsed.trip().getId();
            ParsedTrip first = byId.get(id);
            if (first != null) {
                // Same id twice. We cannot know which copy is right, so keep the first,
                // drop the other and tell the dispatcher exactly what differed.
                String message = "Another record with id " + id + " (start "
                        + RIYADH_HH_MM.format(parsed.trip().getStartTime()) + " Riyadh) was ignored; kept the first one (start "
                        + RIYADH_HH_MM.format(first.trip().getStartTime()) + "). Please confirm the correct time.";
                first.notes().add(message);
                report.reject("Trip #" + index + " (" + id + "): duplicate id. " + message);
                continue;
            }
            byId.put(id, parsed);
        }

        // Pass 2: link drivers. Trips that already happened or are cancelled go in first,
        // then "assigned" trips in start order, so each assignment is checked against everything before it.
        List<ParsedTrip> ordered = new ArrayList<>(byId.values());
        ordered.sort(Comparator
                .comparing((ParsedTrip p) -> p.trip().getStatus() == TripStatus.ASSIGNED)
                .thenComparing(p -> p.trip().getStartTime()));

        Instant now = clock.instant();
        for (ParsedTrip parsed : ordered) {
            Trip trip = parsed.trip();
            String label = "Trip " + trip.getId();

            if (!linkDriver(parsed, drivers, label, report)) {
                continue; // rejected
            }

            boolean notStarted = trip.getStatus() == TripStatus.SCHEDULED || trip.getStatus() == TripStatus.ASSIGNED;
            if (notStarted && trip.getStartTime().isBefore(now)) {
                parsed.notes().add("Start time " + RIYADH_HH_MM.format(trip.getStartTime())
                        + " has already passed but the trip was never started. Please check with the driver/passenger.");
            }

            parsed.notes().forEach(n -> report.correct(label + ": " + n));
            if (!parsed.notes().isEmpty()) {
                trip.setImportNote(String.join(" | ", parsed.notes()));
            }
            tripRepository.save(trip);
            report.tripImported();
        }
    }

    private ParsedTrip parseTrip(JsonNode node, int index, ImportReport report) {
        RecordReader r = new RecordReader(node);
        String id = r.requiredText("id");
        String passengerName = r.requiredText("passenger_name");
        String pickup = r.requiredText("pickup");
        String dropoff = r.optionalText("dropoff");
        Instant start = parseStart(r);
        Integer duration = r.requiredPositiveInt("duration_min");
        Integer passengers = r.requiredPositiveInt("passengers");
        BigDecimal distance = r.optionalNonNegativeDecimal("distance_km");
        TripStatus status = parseStatus(r);
        String driverId = r.optionalText("driver_id");

        String label = "Trip #" + index + (id != null ? " (" + id + ")" : "");
        if (!r.isValid()) {
            report.reject(label + ": " + String.join("; ", r.problems()));
            return null;
        }

        List<String> notes = new ArrayList<>(r.notes());
        if (dropoff == null) {
            notes.add("Drop-off location is missing.");
        }
        if (distance == null) {
            notes.add("Distance is missing, so the price cannot be calculated.");
        }

        Trip trip = new Trip(id, passengerName, pickup, dropoff, start, duration, passengers, distance, status, null);
        return new ParsedTrip(trip, driverId, notes);
    }

    /**
     * Puts the driver on the trip if that is consistent with the rules.
     * Returns false when the record cannot be saved at all.
     */
    private boolean linkDriver(ParsedTrip parsed, Map<String, Driver> drivers, String label, ImportReport report) {
        Trip trip = parsed.trip();
        String driverId = parsed.driverId();
        Driver driver = driverId == null ? null : drivers.get(driverId);

        switch (trip.getStatus()) {
            case SCHEDULED -> {
                if (driverId != null) {
                    parsed.notes().add("Was 'scheduled' but had driver " + driverId + "; removed the driver.");
                }
            }
            case ASSIGNED -> {
                if (driver == null) {
                    trip.setStatus(TripStatus.SCHEDULED);
                    parsed.notes().add("Was 'assigned' to " + (driverId == null ? "no driver" : "unknown driver " + driverId)
                            + "; set back to 'scheduled'.");
                    return true;
                }
                Eligibility eligibility = eligibilityChecker.check(driver, trip);
                if (eligibility.eligible()) {
                    trip.setDriver(driver);
                } else {
                    trip.setStatus(TripStatus.SCHEDULED);
                    parsed.notes().add("Was 'assigned' to " + driverId + " but that breaks the rules ("
                            + String.join("; ", eligibility.reasons()) + "); unassigned and set back to 'scheduled'.");
                }
            }
            case IN_PROGRESS, COMPLETED -> {
                // These already happened: we cannot "undo" them, but a started trip must have a real driver.
                if (driver == null) {
                    report.reject(label + ": status '" + trip.getStatus().apiValue() + "' requires a driver but driver_id is "
                            + (driverId == null ? "empty" : "unknown (" + driverId + ")"));
                    return false;
                }
                trip.setDriver(driver);
            }
            case CANCELLED -> {
                if (driverId != null && driver == null) {
                    parsed.notes().add("Referred to unknown driver " + driverId + "; removed the driver.");
                } else {
                    trip.setDriver(driver); // keep for the record; cancelled trips never cause conflicts
                }
            }
        }
        return true;
    }

    private Instant parseStart(RecordReader r) {
        String text = r.requiredText("start_time");
        if (text == null) {
            return null;
        }
        try {
            // OffsetDateTime understands both "...Z" and "...+03:00", so mixed formats end up as the same UTC instant.
            return OffsetDateTime.parse(text).toInstant();
        } catch (DateTimeParseException e) {
            r.problems().add("'start_time' is not a valid date-time with offset: " + text);
            return null;
        }
    }

    private TripStatus parseStatus(RecordReader r) {
        String text = r.requiredText("status");
        if (text == null) {
            return null;
        }
        return TripStatus.fromApiValue(text).orElseGet(() -> {
            r.problems().add("'status' has unknown value '" + text + "'");
            return null;
        });
    }

    private JsonNode readArray(Path file) {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("Data file not found: " + file.toAbsolutePath());
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(Files.readString(file));
        } catch (IOException | JacksonException e) {
            throw new IllegalStateException("Data file is not valid JSON: " + file.toAbsolutePath(), e);
        }
        if (node == null || !node.isArray()) {
            throw new IllegalStateException("Data file must contain a JSON array: " + file.toAbsolutePath());
        }
        return node;
    }
}
