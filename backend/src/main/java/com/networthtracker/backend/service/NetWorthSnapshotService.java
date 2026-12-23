package com.networthtracker.backend.service;

import com.networthtracker.backend.dto.NetWorthSnapshotResponse;
import com.networthtracker.backend.entity.NetWorthSnapshot;
import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.repository.NetWorthSnapshotRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Writes net worth snapshots (PRD §4.3.6): the app's only memory of what a user
 * was worth on a day that has passed.
 *
 * Both writers land here — the monthly job (NetWorthSnapshotScheduler) and the
 * manual "Save Snapshot" — and neither can produce more than one row per user
 * per date: a second run on a date rewrites the first, because a snapshot means
 * "what I was worth on this date" and a later computation of the same date is the
 * truer one. That also makes the job idempotent, so a retry cannot duplicate.
 */
@Service
public class NetWorthSnapshotService {

    private final NetWorthSnapshotRepository snapshotRepository;
    private final PortfolioService portfolioService;

    // read as UTC wherever it came from, below
    private final Clock clock;

    @Autowired
    public NetWorthSnapshotService(NetWorthSnapshotRepository snapshotRepository,
                                   PortfolioService portfolioService) {
        this(snapshotRepository, portfolioService, Clock.systemUTC());
    }

    // tests pass a clock they can fix, as PriceService's do
    NetWorthSnapshotService(NetWorthSnapshotRepository snapshotRepository,
                            PortfolioService portfolioService,
                            Clock clock) {
        this.snapshotRepository = snapshotRepository;
        this.portfolioService = portfolioService;
        this.clock = clock;
    }

    /**
     * Freeze today's figures for one user. One transaction, so the job can give
     * each user their own and no single failure takes the rest of them down.
     *
     * The totals stored are always the **full** ones, whatever the user's FIRE
     * toggle says: the toggle is a read-time view (net worth minus ppor_value),
     * so flipping it re-reads history instead of rewriting it (see V14).
     */
    @Transactional
    public NetWorthSnapshotResponse snapshotFor(User user) {
        // UTC whatever zone the clock carries: snapshot_date is the key 6.3 joins to
        // fx_rates.rate_date, which holds the feed's own UTC date, so dating a row by
        // the server's local zone would misalign the two either side of midnight —
        // and the one row a month the job writes is kept forever
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        PortfolioTotals totals = portfolioService.computeTotals(user);

        NetWorthSnapshot snapshot = snapshotRepository.findByUserAndSnapshotDate(user, today)
                .orElseGet(() -> newSnapshot(user, today));
        snapshot.setCurrency(totals.currency());
        snapshot.setTotalAssets(totals.totalAssets());
        snapshot.setTotalLiabilities(totals.totalLiabilities());
        snapshot.setNetWorth(totals.netWorth());
        snapshot.setPporValue(totals.pporValue());
        return toResponse(snapshotRepository.save(snapshot));
    }

    private NetWorthSnapshotResponse toResponse(NetWorthSnapshot snapshot) {
        return new NetWorthSnapshotResponse(
                snapshot.getSnapshotDate(),
                snapshot.getTotalAssets(),
                snapshot.getTotalLiabilities(),
                snapshot.getNetWorth(),
                snapshot.getPporValue(),
                snapshot.getCurrency());
    }

    private static NetWorthSnapshot newSnapshot(User user, LocalDate date) {
        NetWorthSnapshot snapshot = new NetWorthSnapshot();
        snapshot.setUser(user);
        snapshot.setSnapshotDate(date);
        return snapshot;
    }
}
