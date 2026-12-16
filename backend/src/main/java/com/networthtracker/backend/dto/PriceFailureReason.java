package com.networthtracker.backend.dto;

/**
 * Why one holding came back from a refresh without a new price (task 5.3).
 *
 * The three are kept apart because the user can act on them differently: a wrong
 * ticker is theirs to fix, a feed that is down is ours and will clear itself, and
 * an unquotable currency is a gap in the FX feed.
 */
public enum PriceFailureReason {

    /** Yahoo answered, and has no such symbol — a typo in the ticker. */
    NOT_FOUND,

    /** No usable answer: a timeout, a 5xx, a 429, or a malformed body. */
    UNAVAILABLE,

    /**
     * A price came back in a currency the FX feed does not cover, so it could never
     * be converted to the user's preferred currency. Storing it would make every
     * later read of this row — and of the whole portfolio summary — throw.
     */
    CURRENCY_UNSUPPORTED
}
