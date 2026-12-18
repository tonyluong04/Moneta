import { formatCurrency } from '@/lib/format';
import { paths } from '@/routes/paths';
import type {
  Asset,
  AssetCategorySummary,
  LivePricedAssetRequest,
  PriceFailureReason,
  PriceSource,
} from '@/types/asset';

/**
 * How a live-priced category reads in the UI. Everything that differs between
 * Shares and Crypto is looked up here by the category's `price_source`, never by
 * its name (PRD §4.3.3) — a renamed category must not change the form.
 */
interface PriceSourceConfig {
  /** PRD §4.3.3: shares are counted, crypto is measured. */
  quantityLabel: string;
  tickerPlaceholder: string;
  quantityPlaceholder: string;
  /** The holdings page's own heading. */
  pageTitle: string;
  /** Where that page lives, for the nav and the overview's card. */
  holdingsPath: string;
  /** PRD §4.3.4: a share has a ticker, a crypto holding has a pair. */
  symbolHeader: string;
  quantityHeader: string;
  emptyState: string;
  /**
   * Shares are grouped by the exchange their ticker names; a crypto pair trades
   * on no single exchange, so that page is one list.
   */
  groupByExchange: boolean;
}

export const PRICE_SOURCE_CONFIG: Record<PriceSource, PriceSourceConfig> = {
  STOCK: {
    quantityLabel: 'Number of Shares',
    tickerPlaceholder: 'E.g., CBA.AX, AAPL',
    quantityPlaceholder: 'E.g., 100',
    pageTitle: 'Shares',
    holdingsPath: paths.shares,
    symbolHeader: 'Symbol / Name',
    quantityHeader: 'Shares',
    emptyState: 'No shares added yet. Add your first holding to start tracking.',
    groupByExchange: true,
  },
  CRYPTO: {
    quantityLabel: 'Quantity',
    tickerPlaceholder: 'E.g., BTC-USD, ETH-AUD',
    quantityPlaceholder: 'E.g., 0.5',
    pageTitle: 'Crypto',
    holdingsPath: paths.crypto,
    symbolHeader: 'Pair / Name',
    quantityHeader: 'Quantity',
    emptyState: 'No crypto added yet. Add your first holding to start tracking.',
    groupByExchange: false,
  },
};

/**
 * The exchanges worth a name, by the suffix Yahoo puts on the ticker. Only the
 * ones a holder here is likely to meet: anything else shows its own suffix
 * rather than disappearing into an "Other" bucket, and a bare ticker is US
 * (PRD §4.3.4).
 */
const TICKER_SUFFIX_EXCHANGE: Record<string, string> = {
  AX: 'ASX',
  NZ: 'NZX',
  L: 'LSE',
  T: 'TSE',
  HK: 'HKEX',
  TO: 'TSX',
  DE: 'XETRA',
};

/**
 * Which exchange a share trades on, read off its ticker. The exchange is not
 * stored anywhere — it is a presentation concern derived from the suffix, which
 * is why grouping happens here and not in a query.
 */
export function exchangeOf(tickerSymbol: string): string {
  const dot = tickerSymbol.lastIndexOf('.');
  if (dot === -1) return 'US';

  const suffix = tickerSymbol.slice(dot + 1).toUpperCase();
  return TICKER_SUFFIX_EXCHANGE[suffix] ?? suffix;
}

/**
 * Ticker + quantity, priced by the feed, rather than a value typed in — the
 * frontend's half of `AssetCategory.isLivePriced()`, and the one place that
 * decision is made.
 */
export function isLivePriced(category: AssetCategorySummary | undefined): boolean {
  return (category?.priceSource ?? null) !== null;
}

/**
 * Live-priced and never priced. Its value is a true 0 — there is no price to
 * multiply the quantity by yet — so neither the figure nor a position% means
 * anything, and both are shown as "not yet" instead. A price that exists but is
 * out of date is a different thing, and 5.7's.
 */
export function isUnpriced(asset: Asset): boolean {
  return isLivePriced(asset.category) && asset.lastLivePrice === null;
}

/**
 * Why a holding came back unpriced, in words, to finish the sentence
 * "AAPL: ...". Each reason says whose problem it is: the first is the user's
 * typo to fix, the other two are ours and worth retrying later.
 */
export const PRICE_FAILURE_MESSAGE: Record<PriceFailureReason, string> = {
  NOT_FOUND: 'no such ticker',
  UNAVAILABLE: 'the price feed did not answer',
  CURRENCY_UNSUPPORTED: 'quoted in a currency we have no exchange rate for',
};

/**
 * A quantity as typed rather than as JavaScript prints it: below 1e-6 a number
 * stringifies in exponential form ("1e-7"), which reads as nonsense in a list and
 * is refused by validateQuantity when it lands back in the edit form. The column
 * keeps 10 decimal places (PRD §4.4), so that is as far as this goes.
 */
export function formatQuantity(quantity: number): string {
  if (Number.isInteger(quantity)) return String(quantity);
  return quantity.toFixed(10).replace(/0+$/, '').replace(/\.$/, '');
}

/**
 * What the API is sent for a live-priced holding, from either form that collects
 * one — the manage panel's and the holdings drawer's. The ticker is stored
 * trimmed and upper-cased either way; doing it here means the row reads back as
 * what was typed. No value and no currency: the feed sets both (PRD §4.3.3).
 */
export interface LivePricedFormValues {
  name: string;
  tickerSymbol: string;
  quantity: string;
}

export function livePricedBody(
  categoryId: number,
  values: LivePricedFormValues,
): LivePricedAssetRequest {
  return {
    name: values.name.trim(),
    categoryId,
    tickerSymbol: values.tickerSymbol.trim().toUpperCase(),
    quantity: Number(values.quantity.trim()),
  };
}

/**
 * A unit price in the currency it is quoted in. Below one unit it is shown to
 * four significant figures rather than the currency's minor unit, because a
 * coin can trade far under a cent — SHIB-USD at 0.00002 would otherwise print
 * US$0.00 (PRD §4.3.4 wants the price the exchange shows).
 */
export function formatUnitPrice(price: number, currency: string): string {
  if (price >= 1) return formatCurrency(price, currency);

  return new Intl.NumberFormat('en-US', {
    style: 'currency',
    currency,
    maximumSignificantDigits: 4,
  }).format(price);
}

/**
 * When a holding was last priced (PRD §4.3.7). `lastPriceUpdatedAt` is the
 * quote's own time written as a LocalDateTime in the server's zone, so it is
 * parsed as local time here — there is no offset on it to honour.
 */
export function formatPricedAt(lastPriceUpdatedAt: string): string {
  return new Date(lastPriceUpdatedAt).toLocaleDateString('en-AU', {
    day: 'numeric',
    month: 'short',
    hour: 'numeric',
    minute: '2-digit',
  });
}
