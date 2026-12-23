package com.networthtracker.backend.service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * One pass over a user's assets and liabilities, converted and summed: what the
 * portfolio overview draws and what a snapshot freezes (PRD §4.3.6).
 *
 * Both readers come from the same walk rather than each summing for itself.
 * Every total is already rounded to {@code currency}'s minor unit, each one once
 * from its own unrounded sum (PRD §4.5.3) — so {@code netWorth} is not
 * {@code totalAssets - totalLiabilities} to the cent, and that is deliberate.
 *
 * @param currency          the user's preferred currency, which every figure is in
 * @param totalAssets       everything owned
 * @param totalLiabilities  everything owed, positive
 * @param netWorth          owned minus owed; the only figure that may be negative
 * @param pporValue         the part of totalAssets that is the user's own home,
 *                          for the FIRE view (6.5). Zero when they have none
 * @param totalByCategoryId one total per asset category, for the overview's
 *                          cards. A snapshot has no use for it
 */
public record PortfolioTotals(
        String currency,
        BigDecimal totalAssets,
        BigDecimal totalLiabilities,
        BigDecimal netWorth,
        BigDecimal pporValue,
        Map<Integer, BigDecimal> totalByCategoryId) {
}
