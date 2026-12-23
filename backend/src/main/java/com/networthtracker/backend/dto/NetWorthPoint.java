package com.networthtracker.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One point on the net worth line: a stored snapshot, converted into the
 * currency the report is asked for.
 *
 * Every figure here was converted at the rates of this point's own
 * {@code snapshotDate}, not today's (PRD §4.3.6) — otherwise last March would
 * move every time the exchange rate did.
 */
public class NetWorthPoint {

    private LocalDate snapshotDate;
    private BigDecimal totalAssets;

    // positive, like the portfolio summary's own total
    private BigDecimal totalLiabilities;

    // the only figure here that may be negative
    private BigDecimal netWorth;

    // the part of totalAssets that was the user's own home. Sent so the FIRE view
    // (6.5) can subtract it from netWorth per point, without this endpoint
    // knowing anything about the toggle
    private BigDecimal pporValue;

    public NetWorthPoint() {}

    public NetWorthPoint(LocalDate snapshotDate, BigDecimal totalAssets, BigDecimal totalLiabilities,
                         BigDecimal netWorth, BigDecimal pporValue) {
        this.snapshotDate = snapshotDate;
        this.totalAssets = totalAssets;
        this.totalLiabilities = totalLiabilities;
        this.netWorth = netWorth;
        this.pporValue = pporValue;
    }

    public LocalDate getSnapshotDate() {
        return snapshotDate;
    }

    public void setSnapshotDate(LocalDate snapshotDate) {
        this.snapshotDate = snapshotDate;
    }

    public BigDecimal getTotalAssets() {
        return totalAssets;
    }

    public void setTotalAssets(BigDecimal totalAssets) {
        this.totalAssets = totalAssets;
    }

    public BigDecimal getTotalLiabilities() {
        return totalLiabilities;
    }

    public void setTotalLiabilities(BigDecimal totalLiabilities) {
        this.totalLiabilities = totalLiabilities;
    }

    public BigDecimal getNetWorth() {
        return netWorth;
    }

    public void setNetWorth(BigDecimal netWorth) {
        this.netWorth = netWorth;
    }

    public BigDecimal getPporValue() {
        return pporValue;
    }

    public void setPporValue(BigDecimal pporValue) {
        this.pporValue = pporValue;
    }
}
