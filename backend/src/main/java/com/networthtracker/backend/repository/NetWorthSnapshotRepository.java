package com.networthtracker.backend.repository;

import com.networthtracker.backend.entity.NetWorthSnapshot;
import com.networthtracker.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Database access for net worth snapshots.
 *
 * Each finder arrives with the ticket that calls it, so nothing here is a method
 * no caller has: 6.3 will add a user's history in date order.
 */
public interface NetWorthSnapshotRepository extends JpaRepository<NetWorthSnapshot, Integer> {

    /**
     * Today's row, if the user already has one — the read half of the upsert the
     * unique index on (user_id, snapshot_date) demands.
     */
    Optional<NetWorthSnapshot> findByUserAndSnapshotDate(User user, LocalDate snapshotDate);

    /** A user's whole history, oldest first — the net worth line, left to right. */
    List<NetWorthSnapshot> findByUserOrderBySnapshotDateAsc(User user);
}
