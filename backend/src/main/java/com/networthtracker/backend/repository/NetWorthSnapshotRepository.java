package com.networthtracker.backend.repository;

import com.networthtracker.backend.entity.NetWorthSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Database access for net worth snapshots.
 *
 * Deliberately empty. Each finder arrives with the ticket that calls it — 6.2
 * needs to look a date up before it writes, 6.3 needs a user's history in date
 * order — so nothing here is a method no caller has.
 */
public interface NetWorthSnapshotRepository extends JpaRepository<NetWorthSnapshot, Integer> {
}
