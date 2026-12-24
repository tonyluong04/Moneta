/**
 * Day-grained date handling, for anything keyed to a single date rather than a
 * month — net worth snapshots, so far. Months live in `month.ts`.
 */

/**
 * An API date string ("2026-11-20") as a local Date.
 *
 * Built from the parts rather than `new Date(iso)`, which reads a bare date as
 * UTC midnight — west of Greenwich that renders as the day before, so the net
 * worth line would plot every snapshot one day early. The same trap `month.ts`
 * avoids in `toMonthParam`.
 */
export function parseApiDate(dateIso: string): Date {
  const [year, month, day] = dateIso.split('-').map(Number);
  return new Date(year, month - 1, day);
}

/**
 * A timestamp as a compact month label for a chart axis, e.g. "Nov 2026".
 *
 * Takes the number the axis actually holds. Going back through an ISO string
 * would reintroduce the shift `parseApiDate` exists to avoid.
 */
export function formatAxisMonth(time: number): string {
  return new Date(time).toLocaleDateString('en-AU', { month: 'short', year: 'numeric' });
}

/**
 * An API date as a full label, e.g. "20 Nov 2026". The axis is month-grained,
 * but a snapshot is of one particular day and a tooltip should say which.
 */
export function formatDateLong(dateIso: string): string {
  return parseApiDate(dateIso).toLocaleDateString('en-AU', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  });
}
