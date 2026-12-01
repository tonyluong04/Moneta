package com.networthtracker.backend.dto;

import com.networthtracker.backend.validation.SupportedCurrency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

// what the frontend sends to add an asset.
public class CreateAssetRequest {

    @NotBlank(message = "Name is required")
    @Size(max = 100, message = "Name must be at most 100 characters")
    private String name;

    // just the id — the service looks up the category and checks you may use it
    @NotNull(message = "Category is required")
    private Integer categoryId;

    /**
     * Required for a category valued by hand, refused for Shares and Crypto — which
     * one depends on the category's price_source, so AssetService checks it, not an
     * annotation here.
     */
    @DecimalMin(value = "0.00", message = "Value cannot be negative")
    @Digits(integer = 13, fraction = 2, message = "Value can have at most 2 decimal places")
    private BigDecimal manualValue;

    // Shares and Crypto only, in Yahoo Finance format (CBA.AX, BTC-USD); stored
    // trimmed and upper-cased
    @Size(max = 20, message = "Ticker must be at most 20 characters")
    private String tickerSymbol;

    // Shares and Crypto only. 10 decimal places so a fraction of a coin survives
    @DecimalMin(value = "0", inclusive = false, message = "Quantity must be more than zero")
    @Digits(integer = 14, fraction = 10, message = "Quantity can have at most 10 decimal places")
    private BigDecimal quantity;

    // ignored for Shares and Crypto: the price service sets it from the quote
    @SupportedCurrency
    private String currency;

    @Size(max = 500, message = "Notes must be at most 500 characters")
    private String notes;

    public CreateAssetRequest() {}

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
