package com.networthtracker.backend.service;

import com.networthtracker.backend.dto.NetWorthPoint;
import com.networthtracker.backend.dto.NetWorthReportResponse;
import com.networthtracker.backend.entity.NetWorthSnapshot;
import com.networthtracker.backend.entity.User;
import com.networthtracker.backend.repository.NetWorthSnapshotRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Assembles the net worth over time payload (PRD §4.3.6): one point per stored
 * snapshot, oldest first, every figure in the user's preferred currency.
 *
 * Separate from BudgetReportService, which converts its whole dashboard at the
 * latest rates so one month reads against one set. History cannot work that way:
 * **each point is converted at the rates of its own snapshot_date**, because a
 * past net worth that moves with today's exchange rate is not a record of
 * anything. That is the single reason this class exists.
 *
 * Only stored rows are returned — nothing live is appended. A point that moved
 * every time it was read would not belong in a series whose promise is "this is
 * what was true then".
 */
@Service
public class NetWorthReportService {

    private final NetWorthSnapshotRepository snapshotRepository;
    private final CurrencyConverter currencyConverter;

    public NetWorthReportService(NetWorthSnapshotRepository snapshotRepository,
                                 CurrencyConverter currencyConverter) {
        this.snapshotRepository = snapshotRepository;
        this.currencyConverter = currencyConverter;
    }

    public NetWorthReportResponse buildReport(User user) {
        String target = user.getPreferredCurrency();

        List<NetWorthPoint> points = new ArrayList<>();
        for (NetWorthSnapshot snapshot : snapshotRepository.findByUserOrderBySnapshotDateAsc(user)) {
            points.add(pointOf(snapshot, target));
        }
        return new NetWorthReportResponse(target, points);
    }

    /**
     * Each figure is already a settled total, so each is converted and rounded on
     * its own — there is nothing here to sum, and nothing to keep unrounded for a
     * later total (PRD §4.5.3).
     *
     * A snapshot whose currency has no stored rate at all throws rather than being
     * dropped: a line that silently misses a point tells the user something false
     * about their past, where a failed request at least says so.
     */
    private NetWorthPoint pointOf(NetWorthSnapshot snapshot, String target) {
        String from = snapshot.getCurrency();
        LocalDate on = snapshot.getSnapshotDate();
        return new NetWorthPoint(
                on,
                currencyConverter.convertAndRound(snapshot.getTotalAssets(), from, target, on),
                currencyConverter.convertAndRound(snapshot.getTotalLiabilities(), from, target, on),
                currencyConverter.convertAndRound(snapshot.getNetWorth(), from, target, on),
                currencyConverter.convertAndRound(snapshot.getPporValue(), from, target, on));
    }
}
