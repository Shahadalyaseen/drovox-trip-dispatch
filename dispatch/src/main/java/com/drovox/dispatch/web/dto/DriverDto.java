package com.drovox.dispatch.web.dto;

import com.drovox.dispatch.model.Driver;

public record DriverDto(String id, String name, String vehicleType, int seats, boolean active) {

    public static DriverDto from(Driver driver) {
        if (driver == null) {
            return null;
        }
        return new DriverDto(driver.getId(), driver.getName(), driver.getVehicleType(), driver.getSeats(), driver.isActive());
    }
}
