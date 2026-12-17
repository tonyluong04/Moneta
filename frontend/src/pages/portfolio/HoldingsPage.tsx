import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Plus, RefreshCw } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { useRefreshPrices } from '@/hooks/useRefreshPrices';
import { fetchAssets } from '@/lib/assetApi';
import { formatCurrency } from '@/lib/format';
import {
  exchangeOf,
  formatPricedAt,
  formatQuantity,
  formatUnitPrice,
  PRICE_SOURCE_CONFIG,
} from '@/lib/pricing';
import { cn } from '@/lib/utils';
import { paths } from '@/routes/paths';
import type { Asset, PriceSource } from '@/types/asset';

/** The four columns of PRD §4.3.4, shared by the head, the group rows and the holdings. */
const GRID = 'grid grid-cols-[minmax(0,1fr)_5rem_9rem_10rem] gap-4';

interface HoldingGroup {
  /** The exchange these holdings trade on; empty on an ungrouped page. */
  name: string;
  holdings: Asset[];
  total: number;
}

function sumValues(holdings: Asset[]): number {
  return holdings.reduce((total, holding) => total + holding.displayValue, 0);
}

/**
 * Largest first, groups and rows alike (PRD §4.3.4). An ungrouped page comes
 * back as one nameless group, so the table has only one shape to render.
 *
 * Sorting and grouping happen here rather than in a query because both are
 * presentation: the order is by converted value, and the exchange is derived
 * from the ticker suffix and stored nowhere.
 */
function groupHoldings(holdings: Asset[], byExchange: boolean): HoldingGroup[] {
  const sorted = [...holdings].sort((a, b) => b.displayValue - a.displayValue);
  if (sorted.length === 0) return [];
  if (!byExchange) return [{ name: '', holdings: sorted, total: sumValues(sorted) }];

  const byExchangeName = new Map<string, Asset[]>();
  for (const holding of sorted) {
    const exchange = exchangeOf(holding.tickerSymbol ?? '');
    const group = byExchangeName.get(exchange);
    if (group) {
      group.push(holding);
    } else {
      byExchangeName.set(exchange, [holding]);
    }
  }

  return [...byExchangeName]
    .map(([name, group]) => ({ name, holdings: group, total: sumValues(group) }))
    .sort((a, b) => b.total - a.total);
}

/** The newest quote on the page, for the one "Prices as of" in the header. */
function latestPricedAt(holdings: Asset[]): string | null {
  const times = holdings
    .map((holding) => holding.lastPriceUpdatedAt)
    .filter((time): time is string => time !== null);
  // ISO-8601 to the same precision, so lexicographic order is chronological
  return times.length === 0 ? null : times.sort().at(-1)!;
}

interface HoldingsPageProps {
  priceSource: PriceSource;
}

/**
 * One page for Shares and Crypto both (PRD §4.3.4), at /portfolio/shares and
 * /portfolio/crypto. Everything that differs between them — the title, the
 * column headers, the empty state, whether rows group by exchange — is looked
 * up by `price_source`, never by a category name.
 *
 * Values are the converted ones, because amounts in different currencies cannot
 * be added; the price column stays in the currency the holding is quoted in, so
 * it matches what the broker or exchange shows. Percentages are of this page's
 * own total, not of all assets — the overview's rings already do that.
 *
 * Clicking a row opens an edit drawer in 5.6; until then Add holding goes to the
 * manage panel, which adds shares and crypto properly as of 5.4.
 */
export default function HoldingsPage({ priceSource }: HoldingsPageProps) {
  const config = PRICE_SOURCE_CONFIG[priceSource];
  // null until the first load lands: no rows and a failed fetch are different
  // things, and must not both read as "you own nothing" (as PortfolioPage has it)
  const [holdings, setHoldings] = useState<Asset[] | null>(null);
  const [loading, setLoading] = useState(true);

  /** The page's own rows, or null when the fetch failed — the toast said why. */
  const fetchHoldings = useCallback(async () => {
    try {
      return await fetchAssets(priceSource);
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not load your holdings');
      return null;
    }
  }, [priceSource]);

  /** A reload keeps the rows it has if the fetch fails, rather than emptying. */
  const reload = useCallback(async () => {
    const rows = await fetchHoldings();
    if (rows) setHoldings(rows);
  }, [fetchHoldings]);

  // only the first load shows "Loading…"; a refresh swaps the rows under you.
  // Each route renders its own module, so moving between Shares and Crypto
  // remounts this and starts over rather than reusing the other's state.
  useEffect(() => {
    let cancelled = false;

    async function loadFirst() {
      const rows = await fetchHoldings();
      if (cancelled) return;
      if (rows) setHoldings(rows);
      setLoading(false);
    }

    loadFirst();
    return () => {
      cancelled = true;
    };
  }, [fetchHoldings]);

  const { refreshing, refresh } = useRefreshPrices(reload, priceSource);

  const rows = holdings ?? [];
  const groups = groupHoldings(rows, config.groupByExchange);
  const total = sumValues(rows);
  const pricedAt = latestPricedAt(rows);
  // the zero guard sits beside the percentage, per the consistency rules
  const percentOfPage = (value: number) => (total > 0 ? (value / total) * 100 : 0);

  // 5.6 opens the edit drawer from here; until then the manage panel is where a
  // holding gets added, and the hash takes the user to it rather than to the hero
  const addHolding = (
    <Button size="sm" asChild>
      <Link to={paths.manageAssets}>
        <Plus />
        Add holding
      </Link>
    </Button>
  );

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-xl font-semibold text-gray-900">{config.pageTitle}</h1>
          {rows.length > 0 && (
            <p className="mt-1 text-2xl font-semibold text-gray-900 tabular-nums">
              {/* every row converts to the user's one preferred currency, so any
                  row answers for the page */}
              {formatCurrency(total, rows[0].displayCurrency, { wholeUnits: true })}
            </p>
          )}
          {pricedAt && (
            <p className="mt-1 text-xs text-gray-500">Prices as of {formatPricedAt(pricedAt)}</p>
          )}
        </div>

        <div className="flex items-center gap-2">
          <Button variant="outline" size="sm" onClick={refresh} disabled={refreshing || loading}>
            <RefreshCw className={cn(refreshing && 'animate-spin')} />
            {refreshing ? 'Refreshing…' : 'Refresh Prices'}
          </Button>
          {addHolding}
        </div>
      </div>

      {loading ? (
        <div className="rounded-xl border border-gray-200 bg-white p-12 text-center text-gray-400">
          Loading…
        </div>
      ) : holdings === null ? (
        // the toast already said what went wrong
        <div className="rounded-xl border border-gray-200 bg-white p-12 text-center text-gray-400">
          Your holdings could not be loaded.
        </div>
      ) : holdings.length === 0 ? (
        <div className="space-y-4 rounded-xl border border-gray-200 bg-white p-12 text-center">
          <p className="text-sm text-gray-500">{config.emptyState}</p>
          <div className="flex justify-center">{addHolding}</div>
        </div>
      ) : (
        <div className="overflow-hidden rounded-xl border border-gray-200 bg-white">
          <div className={cn(GRID, 'px-6 py-3 text-xs font-medium text-gray-500')}>
            <span>{config.symbolHeader}</span>
            <span>{config.quantityHeader}</span>
            <span>Price</span>
            <span className="text-right">Value</span>
          </div>

          {groups.map((group) => (
            <div key={group.name}>
              {group.name && (
                <div
                  className={cn(
                    GRID,
                    'border-t border-gray-100 bg-gray-50 px-6 py-2 text-xs font-semibold text-gray-600',
                  )}
                >
                  <span>{group.name}</span>
                  <span />
                  <span />
                  <span className="text-right tabular-nums">
                    {percentOfPage(group.total).toFixed(2)}%
                  </span>
                </div>
              )}

              {group.holdings.map((holding) => (
                <div
                  key={holding.id}
                  className={cn(GRID, 'items-start border-t border-gray-100 px-6 py-3')}
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold text-gray-900">
                      {holding.tickerSymbol}
                    </p>
                    <p className="truncate text-xs text-gray-500">{holding.name}</p>
                  </div>

                  <p className="text-sm text-gray-900 tabular-nums">
                    {formatQuantity(holding.quantity ?? 0)}
                  </p>

                  <div className="tabular-nums">
                    {holding.lastLivePrice === null ? (
                      <p className="text-sm text-gray-400 italic">Not priced yet</p>
                    ) : (
                      <>
                        <p className="text-sm text-gray-900">
                          {formatUnitPrice(holding.lastLivePrice, holding.currency)}
                        </p>
                        {holding.lastPriceUpdatedAt && (
                          <p className="text-xs text-gray-500">
                            {formatPricedAt(holding.lastPriceUpdatedAt)}
                          </p>
                        )}
                      </>
                    )}
                  </div>

                  <div className="text-right tabular-nums">
                    {holding.lastLivePrice === null ? (
                      // worth a true 0 until it has a price, and the price cell
                      // has already said so — "A$0.00 · 0.0%" would just mislead
                      <p className="text-sm text-gray-400">—</p>
                    ) : (
                      <>
                        <p className="text-sm font-medium text-gray-900">
                          {formatCurrency(holding.displayValue, holding.displayCurrency)}
                        </p>
                        <p className="text-xs text-gray-500">
                          {holding.currency !== holding.displayCurrency &&
                            `${formatCurrency(holding.value, holding.currency)} · `}
                          {percentOfPage(holding.displayValue).toFixed(1)}%
                        </p>
                      </>
                    )}
                  </div>
                </div>
              ))}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
