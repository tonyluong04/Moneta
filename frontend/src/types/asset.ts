/** 'STOCK' and 'CRYPTO' mark the live-priced categories (ticker + quantity); null = valued by hand. */
export type PriceSource = 'STOCK' | 'CRYPTO';

/** Mirrors AssetCategoryResponse — what GET /api/v1/assets/categories returns, in card order. */
export interface AssetCategory {
  id: number;
  name: string;
  description: string | null;
  displayOrder: number;
  priceSource: PriceSource | null;
}

/** Mirrors AssetCategorySummary — the trimmed category nested inside an asset. */
export interface AssetCategorySummary {
  id: number;
  name: string;
  /** Which form the asset uses: a typed value (null) or ticker + quantity. */
  priceSource: PriceSource | null;
}

/** Mirrors AssetResponse. */
export interface Asset {
  id: number;
  name: string;
  category: AssetCategorySummary;
  /** The asset's own native currency, which may differ from the user's current preference. */
  currency: string;
  /** The typed value; null for Shares and Crypto. */
  manualValue: number | null;
  /** Shares and Crypto only, in Yahoo Finance format (e.g. CBA.AX, BTC-USD). */
  tickerSymbol: string | null;
  quantity: number | null;
  /** In `currency`; null until the first price refresh. */
  lastLivePrice: number | null;
  lastPriceUpdatedAt: string | null;
  /** What the asset is worth now, in `currency`: manualValue, or quantity × lastLivePrice (0 until priced). */
  value: number;
  /** `value` converted to the user's preferred currency, rounded to its minor unit. */
  displayValue: number;
  /** The user's preferred currency — what displayValue is in. */
  displayCurrency: string;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

/** What every asset request carries, whichever of the two forms it came from. */
interface AssetRequestBase {
  name: string;
  categoryId: number;
}

/** A category valued by hand: a typed value, and never a ticker. */
export interface ManualAssetRequest extends AssetRequestBase {
  manualValue: number;
}

/**
 * Shares and Crypto: ticker + quantity, and never a value — the price feed values
 * the holding. No currency either; the feed sets it from the quote (PRD §4.3.3).
 */
export interface LivePricedAssetRequest extends AssetRequestBase {
  tickerSymbol: string;
  quantity: number;
}

/**
 * Mirrors CreateAssetRequest. A union, because the backend refuses a value on a
 * live-priced category and refuses a ticker on a manual one: the category's
 * price_source picks the shape, so a mixed payload will not compile.
 *
 * No currency: the backend stores the user's preferred currency when none is sent
 * (the 7.4 dropdown will start sending one for manual rows).
 */
export type CreateAssetRequest = ManualAssetRequest | LivePricedAssetRequest;

/**
 * Mirrors UpdateAssetRequest, where every field is optional and only the ones
 * sent are applied — so a later partial edit (5.6's drawer) types cleanly. The
 * either/or still holds: a value and a ticker can never be sent together, even
 * when the category change is what swaps one valuation for the other.
 */
export type UpdateAssetRequest = Partial<ManualAssetRequest> | Partial<LivePricedAssetRequest>;

/** Mirrors PriceFailureReason — why one holding came back unpriced. */
export type PriceFailureReason = 'NOT_FOUND' | 'UNAVAILABLE' | 'CURRENCY_UNSUPPORTED';

/** Mirrors PriceFailure. */
export interface PriceFailure {
  assetId: number;
  tickerSymbol: string;
  reason: PriceFailureReason;
}

/**
 * Mirrors RefreshPricesResponse. `assets` is every holding the refresh covered,
 * priced or not — the failures are listed again in `failures` with a reason, and
 * a holding that could not be priced keeps the price it already had.
 */
export interface RefreshPricesResponse {
  refreshedAt: string;
  assets: Asset[];
  failures: PriceFailure[];
}
