package com.networthtracker.backend.dto;

import com.networthtracker.backend.validation.SupportedCurrency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

// editing an asset. every field optional — only the ones sent are applied, within
// the category's rules (manual value, or ticker + quantity) — see AssetService.
// unlike a budget row, category here is an ordinary attribute and may change
// (something filed under Other assets, later reclassified as Shares).
public class UpdateAssetRequest {

    @Size(max = 100, message = "Name must be at most 100 characters")
    private String name;

    private Integer categoryId;

    @DecimalMin(value = "0.00", message = "Value cannot be negative")
    @Digits(integer = 13, fraction = 2, message = "Value can have at most 2 decimal places")
    private BigDecimal manualValue;

    @Size(max = 20, message = "Ticker must be at most 20 characters")
    private String tickerSymbol;

    @DecimalMin(value = "0", inclusive = false, message = "Quantity must be more than zero")
    @Digits(integer = 14, fraction = 10, message = "Quantity can have at most 10 decimal places")
    private BigDecimal quantity;

    // ignored for Shares and Crypto: the price service sets it from the quote
    @SupportedCurrency
    private String currency;

    @Size(max = 500, message = "Notes must be at most 500 characters")
    private String notes;

    public UpdateAssetRequest() {}

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Integer categoryId) {
        this.categoryId = categoryId;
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
}
