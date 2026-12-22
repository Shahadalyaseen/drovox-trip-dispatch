package com.drovox.dispatch.model;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "trips")
public class Trip {

    @Id
    private String id;

    @Column(name = "passenger_name", nullable = false)
    private String passengerName;

    @Column(nullable = false)
    private String pickup;

    /** Can be null: one trip in the data has no drop-off. */
    private String dropoff;

    /** Always stored in UTC. Converted to Riyadh time only when shown. */
    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "duration_min", nullable = false)
    private int durationMin;

    @Column(nullable = false)
    private int passengers;

    /** Can be null: then the price cannot be calculated. */
    @Column(name = "distance_km", precision = 10, scale = 2)
    private BigDecimal distanceKm;

    /** Stored as plain text (e.g. "SCHEDULED"), not as H2's own ENUM column type. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(20)")
    private TripStatus status;

    @ManyToOne
    @JoinColumn(name = "driver_id")
    private Driver driver;

    /** What the importer changed or noticed about this record, shown to the dispatcher. */
    @Column(name = "import_note", length = 1000)
    private String importNote;

    /** Optimistic locking: a second save based on a stale copy of the row fails instead of overwriting. */
    @Version
    private Long version;

    protected Trip() {
        // required by JPA
    }

    public Trip(String id, String passengerName, String pickup, String dropoff, Instant startTime,
                int durationMin, int passengers, BigDecimal distanceKm, TripStatus status, Driver driver) {
        this.id = id;
        this.passengerName = passengerName;
        this.pickup = pickup;
        this.dropoff = dropoff;
        this.startTime = startTime;
        this.durationMin = durationMin;
        this.passengers = passengers;
        this.distanceKm = distanceKm;
        this.status = status;
        this.driver = driver;
    }

    /** Trip end = start time + duration. */
    public Instant getEndTime() {
        return startTime.plusSeconds(durationMin * 60L);
    }

    public String getId() {
        return id;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public String getPickup() {
        return pickup;
    }

    public String getDropoff() {
        return dropoff;
    }

    public Instant getStartTime() {
        return startTime;
    }

    public int getDurationMin() {
        return durationMin;
    }

    public int getPassengers() {
        return passengers;
    }

    public BigDecimal getDistanceKm() {
        return distanceKm;
    }

    public TripStatus getStatus() {
        return status;
    }

    public void setStatus(TripStatus status) {
        this.status = status;
    }

    public Driver getDriver() {
        return driver;
    }

    public void setDriver(Driver driver) {
        this.driver = driver;
    }

    public String getImportNote() {
        return importNote;
    }

    public void setImportNote(String importNote) {
        this.importNote = importNote;
    }
}
