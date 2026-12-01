package com.networthtracker.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * An asset as sent back to the frontend.
 *
 * Note the money fields. `value` is what the asset is worth, and is what every
 * display and total reads. For a category valued by hand it equals `manualValue`;
 * for Shares and Crypto it is quantity x lastLivePrice, and `manualValue` is null.
 * Either way `manualValue`, `tickerSymbol` and `quantity` exist to pre-fill the
 * edit form, and `category.priceSource` says which of the two forms to show.
 */
public class AssetResponse {

    private Integer id;
    private String name;
    private AssetCategorySummary category; // nested id + name, like BudgetEntryResponse
    private String currency;
    private BigDecimal manualValue;
    // Shares and Crypto only; null for everything valued by hand
    private String tickerSymbol;
    private BigDecimal quantity;
    // in `currency`; null until the first refresh (5.3), which is when `value` stops being 0
    private BigDecimal lastLivePrice;
    private LocalDateTime lastPriceUpdatedAt;
    // native, rounded to the currency's minor unit
    private BigDecimal value;
    // `value` converted to the user's preferred currency and rounded to its minor
    // unit — what lists show first, with the native `value` beside it
    private BigDecimal displayValue;
    private String displayCurrency;
    private String notes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public AssetResponse() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AssetCategorySummary getCategory() {
        return category;
    }

    public void setCategory(AssetCategorySummary category) {
        this.category = category;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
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

    public BigDecimal getValue() {
        return value;
    }

    public void setValue(BigDecimal value) {
        this.value = value;
    }

    public BigDecimal getDisplayValue() {
        return displayValue;
    }

    public void setDisplayValue(BigDecimal displayValue) {
        this.displayValue = displayValue;
    }

    public String getDisplayCurrency() {
        return displayCurrency;
    }

    public void setDisplayCurrency(String displayCurrency) {
        this.displayCurrency = displayCurrency;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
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
