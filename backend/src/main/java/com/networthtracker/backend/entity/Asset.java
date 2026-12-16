package com.networthtracker.backend.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// something the user owns. debts live in Liability, not here with a sign flag.
@Entity
@Table(name = "assets")
public class Asset {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false, length = 100)
    private String name;

    // a preset or one of this user's own — see AssetCategory
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_category_id")
    private AssetCategory category;

    @Column(nullable = false, length = 3)
    // no default: the service sets it on create, from the request or the user's
    // preferred currency, so a row never silently becomes AUD
    private String currency;

    @Column(columnDefinition = "TEXT")
    private String notes;

    /**
     * What the user says it is worth. Always null for Shares and Crypto, which are
     * valued as quantity x lastLivePrice instead — V13's CHECK refuses a row with both.
     */
    @Column(name = "manual_value", precision = 15, scale = 2)
    private BigDecimal manualValue;

    // ---- live pricing: Shares and Crypto only, null on every other row ----

    // Yahoo Finance format, trimmed and upper-cased — the same key PriceService caches by
    @Column(name = "ticker_symbol", length = 20)
    private String tickerSymbol;

    @Column(precision = 24, scale = 10)
    private BigDecimal quantity;

    @Column(name = "last_live_price", precision = 24, scale = 10)
    private BigDecimal lastLivePrice;

    // the quote's own time — yahoo's regularMarketTime, not when we fetched it, so a
    // friday close still reads friday on a sunday. V8's column comment says "when that
    // fetch happened"; that was the plan before 5.3, and the migration is applied, so its
    // text is frozen
    @Column(name = "last_price_updated_at")
    private LocalDateTime lastPriceUpdatedAt;

    // ---- end live pricing ----

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Asset() {}

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /**
     * What this asset contributes to the portfolio total, in its own currency.
     *
     * The category decides how: Shares and Crypto are quantity x lastLivePrice —
     * worth nothing until a price has been fetched (PRD §4.3.3) — and everything
     * else is the manual value. Unrounded: callers sum first and round once.
     */
    public BigDecimal getValue() {
        if (isLivePriced()) {
            return quantity != null && lastLivePrice != null
                    ? quantity.multiply(lastLivePrice)
                    : BigDecimal.ZERO;
        }
        return manualValue != null ? manualValue : BigDecimal.ZERO;
    }

    // priced from a ticker rather than typed in — read off the category, never its name
    public boolean isLivePriced() {
        return category.isLivePriced();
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AssetCategory getCategory() {
        return category;
    }

    public void setCategory(AssetCategory category) {
        this.category = category;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public BigDecimal getManualValue() {
        return manualValue;
    }

    public void setManualValue(BigDecimal manualValue) {
        this.manualValue = manualValue;
    }

    public String getTickerSymbol() {
        return tickerSymbol;
    }

    public void setTickerSymbol(String tickerSymbol) {
        this.tickerSymbol = tickerSymbol;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getLastLivePrice() {
        return lastLivePrice;
    }

    public void setLastLivePrice(BigDecimal lastLivePrice) {
        this.lastLivePrice = lastLivePrice;
    }

    public LocalDateTime getLastPriceUpdatedAt() {
        return lastPriceUpdatedAt;
    }

    public void setLastPriceUpdatedAt(LocalDateTime lastPriceUpdatedAt) {
        this.lastPriceUpdatedAt = lastPriceUpdatedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
