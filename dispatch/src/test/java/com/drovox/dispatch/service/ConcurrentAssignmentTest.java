package com.drovox.dispatch.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.drovox.dispatch.TestData;
import com.drovox.dispatch.error.ApiException;
import com.drovox.dispatch.model.TripStatus;
import com.drovox.dispatch.repository.DriverRepository;
import com.drovox.dispatch.repository.TripRepository;

/**
 * Two dispatchers assign the same driver to two overlapping trips at the same moment.
 * Exactly one must win; the driver must never end up with both trips.
 */
@SpringBootTest
class ConcurrentAssignmentTest {

    @Autowired
    private TripService tripService;
    @Autowired
    private TripRepository tripRepository;
    @Autowired
    private DriverRepository driverRepository;

    @RepeatedTest(5)
    void sameDriverCannotGetTwoOverlappingTrips() throws Exception {
        TestData.reset(tripRepository, driverRepository); // T-A and T-B overlap

        CountDownLatch startTogether = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<String>> results = new ArrayList<>();
        for (String tripId : List.of("T-A", "T-B")) {
            results.add(pool.submit(() -> {
                startTogether.await();
                try {
                    tripService.assign(tripId, "D1");
                    return "ok";
                } catch (ApiException e) {
                    return e.getCode();
                }
            }));
        }
        startTogether.countDown(); // release both threads at once
        pool.shutdown();
        pool.awaitTermination(30, TimeUnit.SECONDS);

        List<String> outcomes = new ArrayList<>();
        for (Future<String> f : results) {
            outcomes.add(f.get());
        }

        assertEquals(1, outcomes.stream().filter("ok"::equals).count(), "outcomes: " + outcomes);
        assertEquals(1, outcomes.stream().filter("DRIVER_NOT_ELIGIBLE"::equals).count(), "outcomes: " + outcomes);

        long assignedToD1 = tripRepository.findByDriverIdAndStatusNot("D1", TripStatus.CANCELLED).size();
        assertEquals(1, assignedToD1);
    }
}
