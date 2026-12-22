package com.drovox.dispatch.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A driver and their vehicle. Each driver has exactly one vehicle in the data,
 * so the vehicle is stored as two columns here instead of a separate table.
 */
@Entity
@Table(name = "drivers")
public class Driver {

    @Id
    private String id;

    @Column(nullable = false)
    private String name;

    @Column(name = "vehicle_type", nullable = false)
    private String vehicleType;

    @Column(nullable = false)
    private int seats;

    @Column(nullable = false)
    private boolean active;

    protected Driver() {
        // required by JPA
    }

    public Driver(String id, String name, String vehicleType, int seats, boolean active) {
        this.id = id;
        this.name = name;
        this.vehicleType = vehicleType;
        this.seats = seats;
        this.active = active;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public int getSeats() {
        return seats;
    }

    public boolean isActive() {
        return active;
    }
}
