/**
 * Chart series colours — deliberately separate from the seeded category colours.
 *
 * Those are fine as 10px dots beside a text label, but they fail as chart fills:
 * Subscriptions (#8b5cf6) and Insurance (#6366f1) are ΔE 6.3 apart to *normal*
 * vision and 0.8 apart under protanopia, and they sit adjacent in display_order.
 *
 * The values below were checked with the dataviz palette validator against the
 * light chart surface. The budgeted/actual pair passes every gate — lightness
 * band, chroma floor, CVD separation (worst ΔE 24.7 protan) and contrast.
 */
/**
 * Axis, grid and dot presentation shared by the charts. Not colours exactly, but
 * they live here for the same reason the colours do: every chart in the app
 * should look like the same chart, and these were duplicated verbatim between
 * the budget line and the net worth line before they were pulled out.
 */
export const CHART_GRID_STROKE = '#f1f5f9';
export const CHART_TICK = { fill: '#94a3b8', fontSize: 11 } as const;

/** A hollow dot on a line of the given colour, so the line reads through it. */
export function chartDot(stroke: string) {
  return { r: 4, fill: '#ffffff', stroke, strokeWidth: 2 };
}

export const SERIES_BUDGETED = '#2a78d6';
export const SERIES_ACTUAL = '#eb6834';

/** The net-money line. A single series, so there is no categorical separation to check. */
export const LINE_NET = '#2a78d6';

/**
 * Donut slices, in fixed assignment order — never cycled.
 *
 * Capped at four because a pie compares every slice against every other, and
 * under that all-pairs test no five-hue set passed CVD separation. Four does,
 * cleanly. Anything past the top four folds into PIE_OTHER.
 */
export const PIE_SLICES = ['#2a78d6', '#eb6834', '#4a3aa7', '#1baf7a'];

/**
 * The "Other" bucket. Deliberately below the validator's chroma floor: that floor
 * keeps categorical identities apart, and "Other" is a residual rather than an
 * identity, so reading as gray is the point.
 */
export const PIE_OTHER = '#9aa0a6';
