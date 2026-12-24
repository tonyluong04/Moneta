/** Mirrors ExpenseComparison — one expense category for the selected month. */
export interface ExpenseComparison {
  categoryId: number;
  name: string;
  budgeted: number;
  actual: number;
}

/** Mirrors MonthlyNet — one point on the money saved/lost line. */
export interface MonthlyNet {
  month: string; // "2026-09-01"
  income: number;
  expenses: number;
  /** income − expenses; positive means saved, negative means lost. */
  net: number;
}

/** Mirrors NetWorthPoint — one stored snapshot, converted into the report's currency. */
export interface NetWorthPoint {
  snapshotDate: string; // "2026-12-01"
  totalAssets: number;
  totalLiabilities: number;
  /** Owned minus owed; the only figure here that can be negative. */
  netWorth: number;
  /** The part of totalAssets that was the user's own home, for the FIRE view (6.5). */
  pporValue: number;
}

/**
 * Mirrors NetWorthSnapshotResponse — what POST /api/v1/snapshots answers with.
 * The same figures as a point on the line, plus the currency they are in, since
 * this one arrives on its own rather than inside a report that names it.
 */
export interface NetWorthSnapshot extends NetWorthPoint {
  currency: string;
}

/** Mirrors NetWorthReportResponse — the whole net worth line, in one payload. */
export interface NetWorthReport {
  /** Every amount below is already converted into this, each point at its own date's rate. */
  currency: string;
  /** Oldest first. Empty for someone who has not taken a snapshot yet. */
  points: NetWorthPoint[];
}

/** Mirrors BudgetReportResponse — everything the dashboard draws, in one payload. */
export interface BudgetReport {
  /** Echoed back by the API so we can tell which month a response belongs to. */
  month: string;
  /** The user's preferred currency; every amount below is converted into it at the latest rates. */
  currency: string;
  /** Selected month, expense categories only, in display order. */
  expenses: ExpenseComparison[];
  /** A continuous run of months, oldest first. Months with no data are zero-filled. */
  netMoney: MonthlyNet[];
}
