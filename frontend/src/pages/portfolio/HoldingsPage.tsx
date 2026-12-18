import { useCallback, useEffect, useState } from 'react';
import { Plus, RefreshCw } from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import HoldingDrawer, { ADD_NEW } from '@/components/portfolio/holdings/HoldingDrawer';
import { useRefreshPrices } from '@/hooks/useRefreshPrices';
import { fetchAssetCategories, fetchAssets } from '@/lib/assetApi';
import { formatCurrency } from '@/lib/format';
import {
  exchangeOf,
  formatPricedAt,
  formatQuantity,
  formatUnitPrice,
  isUnpriced,
  PRICE_SOURCE_CONFIG,
} from '@/lib/pricing';
import { cn } from '@/lib/utils';
import type { Asset, AssetCategory, PriceSource } from '@/types/asset';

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
 * Clicking a row opens the drawer on it; Add holding opens the same drawer empty.
 * Moving a holding to another category stays the manage panel's job, because each
 * page shows one category and the drawer's is fixed.
 */
export default function HoldingsPage({ priceSource }: HoldingsPageProps) {
  const config = PRICE_SOURCE_CONFIG[priceSource];
  // null until the first load lands: no rows and a failed fetch are different
  // things, and must not both read as "you own nothing" (as PortfolioPage has it)
  const [holdings, setHoldings] = useState<Asset[] | null>(null);
  const [loading, setLoading] = useState(true);
  // the page's own category, for what the drawer adds. Found by price_source, so
  // a renamed category still works; derived from the rows it could not be, since
  // Add holding matters most when there are none
  const [category, setCategory] = useState<AssetCategory | null>(null);
  /** Which row the drawer is open on, ADD_NEW for a blank one, null for closed. */
  const [editing, setEditing] = useState<Asset | typeof ADD_NEW | null>(null);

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
      const [rows, categories] = await Promise.all([
        fetchHoldings(),
        fetchAssetCategories().catch((error: unknown) => {
          // without it there is nothing to add a holding to, so say so rather
          // than quietly dropping Add holding and the drawer
          toast.error(
            error instanceof Error ? error.message : 'Could not load your asset categories',
          );
          return null;
        }),
      ]);
      if (cancelled) return;
      if (rows) setHoldings(rows);
      // in display order, so the first match is the page's own
      setCategory(categories?.find((one) => one.priceSource === priceSource) ?? null);
      setLoading(false);
    }

    loadFirst();
    return () => {
      cancelled = true;
    };
  }, [fetchHoldings, priceSource]);

  const { refreshing, refresh } = useRefreshPrices(reload, priceSource);

  /**
   * A saved row with no price is worth nothing until the feed answers, which
   * reads like the save failed. Adding a holding, or pointing one at a new
   * ticker, lands exactly there — so price it rather than leave the user to.
   *
   * Only when the ticker is new, though: renaming a holding whose ticker the
   * feed cannot price would otherwise refresh, and repeat the same failure
   * toast, on every edit.
   */
  async function onSaved(saved: Asset | null, replaced: Asset | null) {
    if (saved !== null && isUnpriced(saved) && saved.tickerSymbol !== replaced?.tickerSymbol) {
      await refresh();
      return;
    }
    await reload();
  }

  const rows = holdings ?? [];
  const groups = groupHoldings(rows, config.groupByExchange);
  const total = sumValues(rows);
  const pricedAt = latestPricedAt(rows);
  // the zero guard sits beside the percentage, per the consistency rules
  const percentOfPage = (value: number) => (total > 0 ? (value / total) * 100 : 0);

  const addHolding = (
    <Button size="sm" onClick={() => setEditing(ADD_NEW)} disabled={category === null}>
      <Plus />
      Add holding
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
                <button
                  key={holding.id}
                  type="button"
                  onClick={() => setEditing(holding)}
                  // nothing to open the drawer on if the category never loaded
                  disabled={category === null}
                  className={cn(
                    GRID,
                    'w-full items-start border-t border-gray-100 px-6 py-3 text-left',
                    'hover:bg-gray-50 focus-visible:bg-gray-50 focus-visible:outline-none',
                  )}
                >
                  {/* the row's own figures are its accessible name — an aria-label
                      would replace them, and they appear nowhere else */}
                  <span className="sr-only">Edit</span>

                  <span className="block min-w-0">
                    <span className="block truncate text-sm font-semibold text-gray-900">
                      {holding.tickerSymbol}
                    </span>
                    <span className="block truncate text-xs text-gray-500">{holding.name}</span>
                  </span>

                  <span className="block text-sm text-gray-900 tabular-nums">
                    {formatQuantity(holding.quantity ?? 0)}
                  </span>

                  <span className="block tabular-nums">
                    {isUnpriced(holding) ? (
                      <span className="block text-sm text-gray-400 italic">Not priced yet</span>
                    ) : (
                      <>
                        <span className="block text-sm text-gray-900">
                          {formatUnitPrice(holding.lastLivePrice ?? 0, holding.currency)}
                        </span>
                        {holding.lastPriceUpdatedAt && (
                          <span className="block text-xs text-gray-500">
                            {formatPricedAt(holding.lastPriceUpdatedAt)}
                          </span>
                        )}
                      </>
                    )}
                  </span>

                  <span className="block text-right tabular-nums">
                    {isUnpriced(holding) ? (
                      // worth a true 0 until it has a price, and the price cell
                      // has already said so — "A$0.00 · 0.0%" would just mislead
                      <span className="block text-sm text-gray-400">—</span>
                    ) : (
                      <>
                        <span className="block text-sm font-medium text-gray-900">
                          {formatCurrency(holding.displayValue, holding.displayCurrency)}
                        </span>
                        <span className="block text-xs text-gray-500">
                          {holding.currency !== holding.displayCurrency &&
                            `${formatCurrency(holding.value, holding.currency)} · `}
                          {percentOfPage(holding.displayValue).toFixed(1)}%
                        </span>
                      </>
                    )}
                  </span>
                </button>
              ))}
            </div>
          ))}
        </div>
      )}

      {category && (
        <HoldingDrawer
          holding={editing}
          category={category}
          priceSource={priceSource}
          onClose={() => setEditing(null)}
          onSaved={onSaved}
        />
      )}
    </div>
  );
}
