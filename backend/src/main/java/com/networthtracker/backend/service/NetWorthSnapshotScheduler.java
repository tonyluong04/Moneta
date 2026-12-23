package com.networthtracker.backend.service;

import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * When snapshots are taken: the 1st of each month (PRD §4.3.6). Off when
 * moneta.snapshots.enabled=false, so tests and offline runs never write a month
 * nobody asked for — the same switch moneta.fx.enabled gives the rate fetch.
 */
@Component
@ConditionalOnProperty(name = "moneta.snapshots.enabled", havingValue = "true", matchIfMissing = true)
public class NetWorthSnapshotScheduler {

    private static final Logger log = LoggerFactory.getLogger(NetWorthSnapshotScheduler.class);

    private final UserRepository userRepository;
    private final NetWorthSnapshotService snapshotService;

    public NetWorthSnapshotScheduler(UserRepository userRepository,
                                     NetWorthSnapshotService snapshotService) {
        this.userRepository = userRepository;
        this.snapshotService = snapshotService;
    }

    /**
     * 01:30 UTC, half an hour after the FX fetch at 01:00 (FxRateScheduler), so
     * the month is converted at the day's own rates rather than yesterday's — on
     * the one day of the month whose figures are kept forever.
     *
     * The loop lives here, outside the transaction: each user is snapshotted by
     * its own call to the @Transactional service, so a holding in a currency the
     * feed does not cover fails that account alone instead of rolling back
     * everybody's month.
     */
    @Scheduled(cron = "0 30 1 1 * *", zone = "UTC")
    public void snapshotEveryUser() {
        List<User> users = userRepository.findAllWithHoldings();
        int written = 0;
        int failed = 0;

        for (User user : users) {
            try {
                snapshotService.snapshotFor(user);
                written++;
            } catch (RuntimeException e) {
                failed++;
                log.warn("Could not snapshot user {}: {}", user.getId(), e.getMessage());
            }
        }

        log.info("Monthly net worth snapshot: {} written, {} failed", written, failed);
    }
}
