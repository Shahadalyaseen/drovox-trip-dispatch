package com.drovox.dispatch.web;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.drovox.dispatch.TestData;
import com.drovox.dispatch.repository.DriverRepository;
import com.drovox.dispatch.repository.TripRepository;

/** Calls the API like a client would (no page involved) and checks the rules are enforced. */
@SpringBootTest
class TripApiTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private TripRepository tripRepository;
    @Autowired
    private DriverRepository driverRepository;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        TestData.reset(tripRepository, driverRepository);
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions assign(String tripId, String driverId) throws Exception {
        return postJson("/trips/" + tripId + "/assign", "{\"driverId\":\"" + driverId + "\"}");
    }

    @Test
    void listsTodaysTripsSortedByStartWithPrice() throws Exception {
        mvc.perform(get("/trips"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains("T-C", "T-A", "T-X", "T-B", "T-D"))) // T-Z is tomorrow
                .andExpect(jsonPath("$[1].startTime").value("2026-12-15T10:00:00+03:00"))
                .andExpect(jsonPath("$[1].price").value(27.50))   // 10 + 1.75 * 10
                .andExpect(jsonPath("$[0].driver.id").value("D2"));
    }

    @Test
    void filtersByStatusAndSearchesPassengerName() throws Exception {
        mvc.perform(get("/trips").param("status", "scheduled"))
                .andExpect(jsonPath("$[*].id", contains("T-A", "T-B", "T-D")));
        mvc.perform(get("/trips").param("search", "dana"))
                .andExpect(jsonPath("$[*].id", contains("T-D")));
        mvc.perform(get("/trips").param("status", "flying"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_STATUS_FILTER"));
    }

    @Test
    void driversEndpointExplainsWhyDriversAreNotEligible() throws Exception {
        mvc.perform(get("/trips/T-D/drivers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.drivers[?(@.driver.id=='D1')].eligible").value(false))
                .andExpect(jsonPath("$.drivers[?(@.driver.id=='D1')].reasons[0]")
                        .value("Vehicle has 4 seats but the trip has 6 passengers"))
                .andExpect(jsonPath("$.drivers[?(@.driver.id=='D2')].eligible").value(true))
                .andExpect(jsonPath("$.drivers[?(@.driver.id=='D4')].reasons[*]", hasItem("Driver is not active")));
    }

    @Test
    void rejectsIneligibleDriverWithConsistentErrorFormat() throws Exception {
        assign("T-A", "D4")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("DRIVER_NOT_ELIGIBLE"))
                .andExpect(jsonPath("$.message").value("Driver D4 cannot take trip T-A."))
                .andExpect(jsonPath("$.details[0]").value("Driver is not active"))
                .andExpect(jsonPath("$.path").value("/trips/T-A/assign"));
    }

    @Test
    void rejectsSecondTripWithin15MinutesForSameDriver() throws Exception {
        assign("T-A", "D1").andExpect(status().isOk());
        assign("T-B", "D1")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0]", containsString("Time conflict with trip T-A")));
    }

    @Test
    void cancelledTripsDoNotCauseConflicts() throws Exception {
        // D1 has cancelled trip T-X overlapping T-A; that must not block the assignment.
        assign("T-A", "D1").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("assigned"));
    }

    @Test
    void tripCannotStartWithoutDriver() throws Exception {
        mvc.perform(post("/trips/T-A/start"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NO_DRIVER"));
    }

    @Test
    void fullLifecycleAndNoMovingBack() throws Exception {
        assign("T-A", "D1").andExpect(jsonPath("$.status").value("assigned"));
        mvc.perform(post("/trips/T-A/start")).andExpect(jsonPath("$.status").value("in_progress"));

        // cannot cancel or unassign once started
        mvc.perform(post("/trips/T-A/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATUS_TRANSITION"));
        mvc.perform(post("/trips/T-A/unassign")).andExpect(status().isConflict());

        mvc.perform(post("/trips/T-A/complete")).andExpect(jsonPath("$.status").value("completed"));
        mvc.perform(post("/trips/T-A/start")).andExpect(status().isConflict());
    }

    @Test
    void unassignGoesBackToScheduledAndCancelWorksBeforeStart() throws Exception {
        assign("T-A", "D1");
        mvc.perform(post("/trips/T-A/unassign"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("scheduled"))
                .andExpect(jsonPath("$.driver").value(nullValue()));
        mvc.perform(post("/trips/T-A/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelled"));
        assign("T-A", "D1").andExpect(status().isConflict());
    }

    @Test
    void badRequestsGetClearErrors() throws Exception {
        postJson("/trips/T-A/assign", "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        postJson("/trips/T-A/assign", "not json")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_BODY"));
        assign("T-NOPE", "D1")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("TRIP_NOT_FOUND"));
        assign("T-A", "D99")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("DRIVER_NOT_FOUND"));
    }

    @Test
    void summaryCountsTodaysTripsByStatus() throws Exception {
        mvc.perform(get("/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countsByStatus.scheduled").value(3))
                .andExpect(jsonPath("$.countsByStatus.in_progress").value(1))
                .andExpect(jsonPath("$.countsByStatus.cancelled").value(1))
                .andExpect(jsonPath("$.countsByStatus.completed").value(0))
                .andExpect(jsonPath("$.upcomingWithoutDriver").value(3));
    }
}
