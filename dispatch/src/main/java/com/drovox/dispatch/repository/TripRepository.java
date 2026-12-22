package com.drovox.dispatch.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.drovox.dispatch.model.Trip;
import com.drovox.dispatch.model.TripStatus;

import jakarta.persistence.LockModeType;

public interface TripRepository extends JpaRepository<Trip, String> {

    /** Trips starting in [from, to), earliest first. Used for "today's trips". */
    List<Trip> findByStartTimeGreaterThanEqualAndStartTimeLessThanOrderByStartTimeAsc(Instant from, Instant to);

    /** Every trip of a driver that still occupies their time (cancelled trips do not count). */
    List<Trip> findByDriverIdAndStatusNot(String driverId, TripStatus status);

    /** SELECT ... FOR UPDATE on the trip row, so two requests cannot change the same trip at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trip t where t.id = :id")
    Optional<Trip> findByIdForUpdate(@Param("id") String id);
}
