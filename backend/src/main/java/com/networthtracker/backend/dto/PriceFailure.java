package com.networthtracker.backend.dto;

/**
 * One holding a refresh could not price. The asset keeps whatever price it had,
 * so the row is still worth something — it is simply no fresher than it was.
 */
public class PriceFailure {

    private Integer assetId;
    private String tickerSymbol;
    private PriceFailureReason reason;

    public PriceFailure() {}

    public PriceFailure(Integer assetId, String tickerSymbol, PriceFailureReason reason) {
        this.assetId = assetId;
        this.tickerSymbol = tickerSymbol;
        this.reason = reason;
    }

    public Integer getAssetId() {
        return assetId;
    }

    public void setAssetId(Integer assetId) {
        this.assetId = assetId;
    }

    public String getTickerSymbol() {
        return tickerSymbol;
    }

    public void setTickerSymbol(String tickerSymbol) {
        this.tickerSymbol = tickerSymbol;
    }

    public PriceFailureReason getReason() {
        return reason;
    }

    public void setReason(PriceFailureReason reason) {
        this.reason = reason;
    }
}
