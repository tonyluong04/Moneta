import type { AssetCategorySummary, PriceFailureReason, PriceSource } from '@/types/asset';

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
}

export const PRICE_SOURCE_CONFIG: Record<PriceSource, PriceSourceConfig> = {
  STOCK: {
    quantityLabel: 'Number of Shares',
    tickerPlaceholder: 'E.g., CBA.AX, AAPL',
    quantityPlaceholder: 'E.g., 100',
  },
  CRYPTO: {
    quantityLabel: 'Quantity',
    tickerPlaceholder: 'E.g., BTC-USD, ETH-AUD',
    quantityPlaceholder: 'E.g., 0.5',
  },
};

/**
 * Ticker + quantity, priced by the feed, rather than a value typed in — the
 * frontend's half of `AssetCategory.isLivePriced()`, and the one place that
 * decision is made.
 */
export function isLivePriced(category: AssetCategorySummary | undefined): boolean {
  return (category?.priceSource ?? null) !== null;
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
