package com.networthtracker.backend.service;

/**
 * What a price lookup came back with. The two failures are kept apart because
 * they mean different things later: a ticker Yahoo does not know is the user's
 * mistake ("Ticker not found"), while a feed that is down keeps the last known
 * price with a warning (PRD §4.3.7).
 */
public sealed interface PriceResult {

    /** A usable price came back. */
    record Found(PriceQuote quote) implements PriceResult {
    }

    /** Yahoo answered, and has no such symbol. */
    record NotFound(String symbol) implements PriceResult {
    }

    /** No usable answer: timeout, 5xx, 429, a malformed body, or a price that is not positive. */
    record Unavailable(String symbol) implements PriceResult {
    }
}
