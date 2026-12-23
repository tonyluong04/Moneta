package com.networthtracker.backend.dto;

import java.util.List;

// everything the net worth over time chart draws: one point per stored snapshot,
// oldest first. No as-of date for the rates, the same as the budget report —
// GET /api/v1/currencies already answers that (7.2).
public class NetWorthReportResponse {

    // the currency every point is in: the user's preference now, not whatever each
    // snapshot was stored in
    private String currency;

    // empty for a user who has not collected a snapshot yet, which is a normal
    // screen rather than an error
    private List<NetWorthPoint> points;

    public NetWorthReportResponse() {}

    public NetWorthReportResponse(String currency, List<NetWorthPoint> points) {
        this.currency = currency;
        this.points = points;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public List<NetWorthPoint> getPoints() {
        return points;
    }

    public void setPoints(List<NetWorthPoint> points) {
        this.points = points;
    }
}
