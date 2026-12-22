package com.drovox.dispatch.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.drovox.dispatch.service.TripService;
import com.drovox.dispatch.service.TripSummary;

@RestController
public class SummaryController {

    private final TripService tripService;

    public SummaryController(TripService tripService) {
        this.tripService = tripService;
    }

    /** GET /summary: today's trip count per status, and upcoming trips that still have no driver. */
    @GetMapping("/summary")
    public TripSummary summary() {
        return tripService.summary();
    }
}
