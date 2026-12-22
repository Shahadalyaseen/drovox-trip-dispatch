package com.drovox.dispatch.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.drovox.dispatch.model.Driver;

import jakarta.persistence.LockModeType;

public interface DriverRepository extends JpaRepository<Driver, String> {

    /**
     * SELECT ... FOR UPDATE on the driver row.
     * While one transaction holds this lock, a second transaction asking for the same driver waits
     * until the first one commits. This is what stops two dispatchers double-booking one driver.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Driver d where d.id = :id")
    Optional<Driver> findByIdForUpdate(@Param("id") String id);
}
