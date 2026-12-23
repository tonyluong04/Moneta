package com.networthtracker.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

// one frozen snapshot of a user's net worth (PRD §4.3.6). Every figure is in
// `currency`, the preferred currency at the moment the snapshot was taken.
public class NetWorthSnapshotResponse {

    // the date the figures are about
    private LocalDate snapshotDate;

    private BigDecimal totalAssets;

    // positive, like the portfolio summary's own total
    private BigDecimal totalLiabilities;

    // owned minus owed; the only figure here that may be negative
    private BigDecimal netWorth;

    // the part of totalAssets that is the user's own home, which the FIRE view
    // subtracts (6.5). Zero for a user with no home
    private BigDecimal pporValue;

    private String currency;

    public NetWorthSnapshotResponse() {}

    public NetWorthSnapshotResponse(LocalDate snapshotDate, BigDecimal totalAssets,
                                    BigDecimal totalLiabilities, BigDecimal netWorth,
                                    BigDecimal pporValue, String currency) {
        this.snapshotDate = snapshotDate;
        this.totalAssets = totalAssets;
        this.totalLiabilities = totalLiabilities;
        this.netWorth = netWorth;
        this.pporValue = pporValue;
        this.currency = currency;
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

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }
}
