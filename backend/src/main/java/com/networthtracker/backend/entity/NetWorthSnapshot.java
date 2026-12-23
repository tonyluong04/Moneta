package com.networthtracker.backend.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * What one user was worth on one date (PRD §4.3.6). One row = "Tony, 1 December
 * 2026, net worth A$900,000".
 *
 * A snapshot is a historical record, not a calculation: every other total in the
 * app is recomputed from live rows whenever it is read, while this one is frozen
 * when written. That is the entire value of it — it is the only thing that
 * remembers what a holding was worth before it was edited. Why each column is
 * shaped the way it is, is recorded once, in V14.
 */
@Entity
@Table(name = "net_worth_snapshots")
public class NetWorthSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    // who this snapshot is of
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    // the date the figures are about, not when the row was written
    @Column(name = "snapshot_date", nullable = false)
    private LocalDate snapshotDate;

    // no zero default on the three totals, unlike BudgetEntry's amounts: zero is a
    // real budget but a lie about a net worth, and a writer that forgot to set one
    // should fail loudly on NOT NULL rather than freeze a 0.00 snapshot that
    // nothing can reconstruct
    @Column(name = "total_assets", nullable = false, precision = 22, scale = 2)
    private BigDecimal totalAssets;

    // positive, like Liability.balance and the portfolio summary's own total
    @Column(name = "total_liabilities", nullable = false, precision = 22, scale = 2)
    private BigDecimal totalLiabilities;

    // stored rather than derived, and the only one of the four that may be negative
    @Column(name = "net_worth", nullable = false, precision = 22, scale = 2)
    private BigDecimal netWorth;

    // how much of totalAssets was the user's own home, so the FIRE toggle (6.5) can
    // take it back out of every past point. Zero is the honest default here: a user
    // with no home has none of it
    @Column(name = "ppor_value", nullable = false, precision = 22, scale = 2)
    private BigDecimal pporValue = BigDecimal.ZERO;

    // the currency all four figures were converted into at snapshot time. No
    // default: 6.2 sets it from the user's preferred currency, so a row never
    // silently becomes AUD
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    // a same-date snapshot overwrites the first (6.2), so this is when the figures
    // standing in the row were computed
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public NetWorthSnapshot() {}

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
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

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
