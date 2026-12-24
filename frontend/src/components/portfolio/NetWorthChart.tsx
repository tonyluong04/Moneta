import { useCallback, useEffect, useMemo, useState } from 'react';
import { Camera } from 'lucide-react';
import {
  CartesianGrid,
  Line,
  LineChart,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { CHART_GRID_STROKE, CHART_TICK, chartDot, LINE_NET } from '@/lib/chartColors';
import { formatAxisMonth, formatDateLong, parseApiDate } from '@/lib/date';
import { formatAxisCurrency, formatCurrency } from '@/lib/format';
import { fetchNetWorthHistory, saveSnapshot } from '@/lib/portfolioApi';
import type { NetWorthPoint, NetWorthReport } from '@/types/report';

/** A day either side, so a lone snapshot centres instead of pinning to the edge. */
const ONE_DAY_MS = 24 * 60 * 60 * 1000;

interface NetWorthChartProps {
  /**
   * False when the user owns nothing at all, which disables Save Snapshot.
   * PRD §4.3.6: someone who has entered nothing is not given a row of zeros —
   * an empty chart reads as "not started", a dot at zero reads as "broke". The
   * scheduled job skips them; this is the same rule for the button, and the
   * figures have to come from the page because this card reads a different
   * endpoint that cannot tell an empty portfolio from a poor one.
   */
  hasHoldings: boolean;
}

/** A point with its date pre-parsed to the timestamp the axis plots against. */
interface PlottedPoint extends NetWorthPoint {
  time: number;
}

interface NetWorthTooltipProps {
  active?: boolean;
  payload?: Array<{ payload: PlottedPoint }>;
  currency: string;
}

/**
 * All three figures, not just the plotted one — the same reasoning as the budget
 * dashboard's net money tooltip. A net worth of A$576,910 reads very differently
 * once you can see it is A$876,910 owned against A$300,000 owed.
 */
function NetWorthTooltip({ active, payload, currency }: NetWorthTooltipProps) {
  const point = payload?.[0]?.payload;
  if (!active || !point) return null;

  return (
    <div className="rounded-xl border border-gray-200 bg-white px-3 py-2 text-xs shadow-md">
      <p className="font-semibold text-gray-900">{formatDateLong(point.snapshotDate)}</p>
      <dl className="mt-1.5 space-y-0.5 tabular-nums">
        <div className="flex justify-between gap-6">
          <dt className="text-gray-500">Assets</dt>
          <dd className="text-gray-800">{formatCurrency(point.totalAssets, currency)}</dd>
        </div>
        <div className="flex justify-between gap-6">
          <dt className="text-gray-500">Liabilities</dt>
          <dd className="text-gray-800">−{formatCurrency(point.totalLiabilities, currency)}</dd>
        </div>
        <div className="mt-1 flex justify-between gap-6 border-t border-gray-100 pt-1">
          <dt className="text-gray-500">Net worth</dt>
          <dd className="font-medium text-gray-900">{formatCurrency(point.netWorth, currency)}</dd>
        </div>
      </dl>
    </div>
  );
}

/**
 * The line itself. Split out so the currency comes from a report that is known
 * to exist, rather than from a fallback that would quietly claim AUD.
 *
 * Two things it deliberately does differently from the budget dashboard's line:
 *
 * - **The x axis is real time, not evenly spaced categories.** Snapshots are per
 *   *day* (6.1), so they arrive at irregular intervals — the 1st of two months,
 *   then three saves in one week. A category axis would space those evenly and
 *   quietly claim the gaps were equal.
 * - **The y axis is fitted, not zero-based.** Going from A$900k to A$950k is a
 *   real move that a zero baseline draws as a flat line. The dashed zero line
 *   appears only when a point is genuinely below water, which is the one case
 *   where zero is worth seeing.
 */
function NetWorthLine({ report }: { report: NetWorthReport }) {
  const points: PlottedPoint[] = useMemo(
    () =>
      report.points.map((point) => ({
        ...point,
        time: parseApiDate(point.snapshotDate).getTime(),
      })),
    [report],
  );

  const currency = report.currency;
  const everBelowWater = points.some((point) => point.netWorth < 0);
  const single = points.length === 1;
  const domain: [number, number] = single
    ? [points[0].time - ONE_DAY_MS, points[0].time + ONE_DAY_MS]
    : [points[0].time, points[points.length - 1].time];

  return (
    <>
      <ResponsiveContainer width="100%" height={260}>
        <LineChart data={points} margin={{ top: 8, right: 24, bottom: 4, left: 4 }}>
          <CartesianGrid vertical={false} stroke={CHART_GRID_STROKE} />
          <XAxis
            dataKey="time"
            type="number"
            scale="time"
            domain={domain}
            tickFormatter={formatAxisMonth}
            tick={CHART_TICK}
            axisLine={false}
            tickLine={false}
            interval="preserveStartEnd"
            minTickGap={24}
          />
          <YAxis
            domain={['auto', 'auto']}
            tickFormatter={
              // wrapped because recharts passes (value, index), and that index
              // would land on formatAxisCurrency's currency parameter
              (value: number) => formatAxisCurrency(value, currency)
            }
            tick={CHART_TICK}
            axisLine={false}
            tickLine={false}
            width={88}
          />
          <Tooltip content={<NetWorthTooltip currency={currency} />} />

          {/* only when it means something: below this line you owe more than you own */}
          {everBelowWater && <ReferenceLine y={0} stroke="#cbd5e1" strokeDasharray="4 4" />}

          <Line
            type="monotone"
            dataKey="netWorth"
            stroke={LINE_NET}
            strokeWidth={2}
            dot={chartDot(LINE_NET)}
            activeDot={{ r: 6 }}
          />
        </LineChart>
      </ResponsiveContainer>

      {single && (
        <p className="text-center text-xs text-gray-400">
          One snapshot so far — the line appears from two on.
        </p>
      )}
    </>
  );
}

/**
 * Net worth over time (PRD §4.3.6), drawn from stored snapshots and nothing else.
 *
 * It fetches its own history rather than being fed by the page: the figures come
 * from a different endpoint than the portfolio summary, and are converted
 * differently — each point at the rates of its own date (6.3), where the summary
 * uses today's. `HoldingsPage` and `AssetManager` fetch for themselves the same way.
 */
export default function NetWorthChart({ hasHoldings }: NetWorthChartProps) {
  const [report, setReport] = useState<NetWorthReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [failed, setFailed] = useState(false);
  const [saving, setSaving] = useState(false);

  // one fetch path for the first load and for every reload after a save, so the
  // save can await it and the button stays busy until the new figures are in
  const loadHistory = useCallback(async () => {
    try {
      setReport(await fetchNetWorthHistory());
      setFailed(false);
    } catch (error) {
      setFailed(true);
      toast.error(error instanceof Error ? error.message : 'Could not load your net worth history');
    }
  }, []);

  useEffect(() => {
    let cancelled = false;

    async function first() {
      await loadHistory();
      if (!cancelled) setLoading(false);
    }

    first();
    return () => {
      cancelled = true;
    };
  }, [loadHistory]);

  async function onSaveSnapshot() {
    setSaving(true);
    try {
      const saved = await saveSnapshot();
      // a second save on a date rewrites that date's row rather than adding one
      const rewritten = report?.points.some((point) => point.snapshotDate === saved.snapshotDate);
      toast.success(
        `${rewritten ? "Today's snapshot updated" : 'Snapshot saved'} — ${formatCurrency(
          saved.netWorth,
          saved.currency,
        )}`,
      );
      await loadHistory();
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not save a snapshot');
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="bg-white rounded-xl border border-gray-200 p-6">
      <div className="mb-4 flex items-center justify-between gap-4">
        <div>
          <h2 className="text-sm font-semibold text-gray-900">Net worth over time</h2>
          <p className="text-xs text-gray-400">A snapshot is taken on the 1st of each month</p>
        </div>
        <Button
          variant="outline"
          size="sm"
          onClick={onSaveSnapshot}
          disabled={saving || loading || !hasHoldings}
        >
          <Camera aria-hidden="true" />
          {saving ? 'Saving…' : 'Save Snapshot'}
        </Button>
      </div>

      {loading ? (
        <p className="py-12 text-center text-sm text-gray-400">Loading…</p>
      ) : failed ? (
        // never the empty state: "you have no history" and "we could not read it"
        // are different things, and only one of them is the user's to fix
        <p className="py-12 text-center text-sm text-gray-400">
          Your net worth history could not be loaded.
        </p>
      ) : !report || report.points.length === 0 ? (
        <p className="py-12 text-center text-sm text-gray-400">
          {hasHoldings
            ? 'No snapshots yet — save one to start the line, or wait for the 1st.'
            : 'Add an asset or a liability first — there is nothing to snapshot yet.'}
        </p>
      ) : (
        <NetWorthLine report={report} />
      )}
    </section>
  );
}
