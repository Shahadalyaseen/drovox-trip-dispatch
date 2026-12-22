package com.drovox.dispatch.web.dto;

import java.util.List;

/**
 * Response of GET /trips/{id}/drivers.
 * tripAssignable is false when the trip's status does not allow assigning at all
 * (in progress, completed or cancelled), whatever the drivers' eligibility.
 */
public record TripDriversResponse(String tripId, String tripStatus, boolean tripAssignable, List<DriverEligibilityDto> drivers) {
}
