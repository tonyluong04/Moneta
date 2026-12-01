package com.networthtracker.backend.service;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One live price, as the feed quoted it (PRD §4.3.7).
 *
 * @param symbol   the ticker, trimmed and upper-cased — "AAPL", "CBA.AX", "BTC-USD"
 * @param price    price per unit in {@code currency}, already in whole units
 *                 (a London quote in pence arrives here in pounds)
 * @param currency the quote currency, normalised: "GBP", never "GBp"
 * @param asOf     when the feed last priced it — not when we fetched it, so a
 *                 Friday close still reads as Friday on a Sunday
 */
public record PriceQuote(String symbol, BigDecimal price, String currency, Instant asOf) {
}
