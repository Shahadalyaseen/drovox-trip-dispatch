package com.drovox.dispatch.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.drovox.dispatch.error.ApiException;
import com.drovox.dispatch.model.Trip;
import com.drovox.dispatch.model.TripStatus;
import com.drovox.dispatch.service.Eligibility;
import com.drovox.dispatch.service.PriceCalculator;
import com.drovox.dispatch.service.TripService;
import com.drovox.dispatch.web.dto.AssignRequest;
import com.drovox.dispatch.web.dto.DriverDto;
import com.drovox.dispatch.web.dto.DriverEligibilityDto;
import com.drovox.dispatch.web.dto.TripDriversResponse;
import com.drovox.dispatch.web.dto.TripDto;

import jakarta.validation.Valid;

/**
 * HTTP layer only: read the request, call TripService, turn the result into JSON.
 * No business rules here, so they cannot be skipped by calling the API directly.
 */
@RestController
@RequestMapping("/trips")
public class TripController {

    private final TripService tripService;
    private final PriceCalculator priceCalculator;

    public TripController(TripService tripService, PriceCalculator priceCalculator) {
        this.tripService = tripService;
        this.priceCalculator = priceCalculator;
    }

    /** GET /trips?status=scheduled&search=محمد */
    @GetMapping
    public List<TripDto> list(@RequestParam(required = false) String status,
                              @RequestParam(required = false) String search) {
        TripStatus statusFilter = null;
        if (status != null && !status.isBlank()) {
            statusFilter = TripStatus.fromApiValue(status).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                    "INVALID_STATUS_FILTER", "Unknown status '" + status
                    + "'. Use one of: scheduled, assigned, in_progress, completed, cancelled."));
        }
        return tripService.todaysTrips(statusFilter, search).stream().map(this::toDto).toList();
    }

    @GetMapping("/{id}")
    public TripDto get(@PathVariable String id) {
        return toDto(tripService.getTrip(id));
    }

    @GetMapping("/{id}/drivers")
    public TripDriversResponse drivers(@PathVariable String id) {
        Trip trip = tripService.getTrip(id);
        List<DriverEligibilityDto> drivers = tripService.driversForTrip(id).stream()
                .map(e -> toDto(e, trip))
                .toList();
        boolean assignable = trip.getStatus() == TripStatus.SCHEDULED || trip.getStatus() == TripStatus.ASSIGNED;
        return new TripDriversResponse(trip.getId(), trip.getStatus().apiValue(), assignable, drivers);
    }

    @PostMapping("/{id}/assign")
    public TripDto assign(@PathVariable String id, @Valid @RequestBody AssignRequest request) {
        return toDto(tripService.assign(id, request.driverId().trim()));
    }

    @PostMapping("/{id}/unassign")
    public TripDto unassign(@PathVariable String id) {
        return toDto(tripService.unassign(id));
    }

    @PostMapping("/{id}/start")
    public TripDto start(@PathVariable String id) {
        return toDto(tripService.start(id));
    }

    @PostMapping("/{id}/complete")
    public TripDto complete(@PathVariable String id) {
        return toDto(tripService.complete(id));
    }

    @PostMapping("/{id}/cancel")
    public TripDto cancel(@PathVariable String id) {
        return toDto(tripService.cancel(id));
    }

    private TripDto toDto(Trip trip) {
        return TripDto.from(trip, priceCalculator.priceFor(trip).orElse(null));
    }

    private DriverEligibilityDto toDto(Eligibility eligibility, Trip trip) {
        boolean assignedHere = trip.getDriver() != null && trip.getDriver().getId().equals(eligibility.driver().getId());
        return new DriverEligibilityDto(DriverDto.from(eligibility.driver()), eligibility.eligible(),
                eligibility.reasons(), assignedHere);
    }
}
