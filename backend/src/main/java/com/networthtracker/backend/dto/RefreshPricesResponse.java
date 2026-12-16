package com.networthtracker.backend.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * What a price refresh came back with (task 5.3, PRD §4.3.7).
 *
 * {@code assets} is every holding the refresh covered, not only the ones that
 * changed: the page replaces its rows from this list rather than merging two
 * sources of truth. A holding that failed is in both lists — in {@code assets}
 * with the price it already had, and in {@code failures} with the reason why.
 *
 * {@code refreshedAt} is when this refresh ran. Each row's own
 * {@code lastPriceUpdatedAt} is the quote's time, which is older — a Friday close
 * read on a Sunday still says Friday — so the two together say both "we asked
 * just now" and "this is how fresh the price itself is".
 */
public class RefreshPricesResponse {

    private LocalDateTime refreshedAt;
    private List<AssetResponse> assets;
    private List<PriceFailure> failures;

    public RefreshPricesResponse() {}

    public LocalDateTime getRefreshedAt() {
        return refreshedAt;
    }

    public void setRefreshedAt(LocalDateTime refreshedAt) {
        this.refreshedAt = refreshedAt;
    }

    public List<AssetResponse> getAssets() {
        return assets;
    }

    public void setAssets(List<AssetResponse> assets) {
        this.assets = assets;
    }

    public List<PriceFailure> getFailures() {
        return failures;
    }

    public void setFailures(List<PriceFailure> failures) {
        this.failures = failures;
    }
}
