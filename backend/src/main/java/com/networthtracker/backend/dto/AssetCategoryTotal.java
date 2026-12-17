package com.networthtracker.backend.dto;

import com.networthtracker.backend.entity.PriceSource;

import java.math.BigDecimal;

// one asset category's total across all its assets — one card on the portfolio overview
public class AssetCategoryTotal {

    private Integer categoryId;
    private String name;
    private String description; // the card subtitle
    private BigDecimal total;

    // STOCK or CRYPTO marks the two cards that link to a holdings page; null is a
    // category valued by hand. The overview must not decide that by name (PRD §4.3.2)
    private PriceSource priceSource;

    public AssetCategoryTotal() {}

    public AssetCategoryTotal(Integer categoryId, String name, String description,
                              BigDecimal total, PriceSource priceSource) {
        this.categoryId = categoryId;
        this.name = name;
        this.description = description;
        this.total = total;
        this.priceSource = priceSource;
    }

    public Integer getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Integer categoryId) {
        this.categoryId = categoryId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public PriceSource getPriceSource() {
        return priceSource;
    }

    public void setPriceSource(PriceSource priceSource) {
        this.priceSource = priceSource;
    }
}
