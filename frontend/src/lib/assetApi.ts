import { apiFetch } from '@/lib/api';
import type {
  Asset,
  AssetCategory,
  CreateAssetRequest,
  PriceSource,
  RefreshPricesResponse,
  UpdateAssetRequest,
} from '@/types/asset';

/** `?priceSource=STOCK`, or nothing at all when the whole portfolio is wanted. */
function priceSourceQuery(priceSource?: PriceSource): string {
  return priceSource ? `?priceSource=${priceSource}` : '';
}

/** GET /api/v1/assets/categories — the 8 seeded categories, in card order. */
export function fetchAssetCategories(): Promise<AssetCategory[]> {
  return apiFetch<AssetCategory[]>('/api/v1/assets/categories');
}

/**
 * GET /api/v1/assets — every asset the user owns, ordered by category then name.
 * A priceSource narrows it to one holdings page's own holdings; the ordering
 * each page wants is by value, which it does itself.
 */
export function fetchAssets(priceSource?: PriceSource): Promise<Asset[]> {
  return apiFetch<Asset[]>(`/api/v1/assets${priceSourceQuery(priceSource)}`);
}

/** POST /api/v1/assets — the backend fills in the user's preferred currency. */
export function createAsset(body: CreateAssetRequest): Promise<Asset> {
  return apiFetch<Asset>('/api/v1/assets', {
    method: 'POST',
    body: JSON.stringify(body),
  });
}

/** PUT /api/v1/assets/{id} — partial update; only the fields sent are applied. */
export function updateAsset(id: number, body: UpdateAssetRequest): Promise<Asset> {
  return apiFetch<Asset>(`/api/v1/assets/${id}`, {
    method: 'PUT',
    body: JSON.stringify(body),
  });
}

/**
 * POST /api/v1/assets/refresh-prices — prices the user's live-priced holdings
 * from the feed. No body. Each holdings page sends its own priceSource so it
 * refreshes only what it shows; the manage panel lists both and sends none.
 */
export function refreshPrices(priceSource?: PriceSource): Promise<RefreshPricesResponse> {
  return apiFetch<RefreshPricesResponse>(
    `/api/v1/assets/refresh-prices${priceSourceQuery(priceSource)}`,
    { method: 'POST' },
  );
}

/** DELETE /api/v1/assets/{id} — 204, no body. */
export function deleteAsset(id: number): Promise<void> {
  return apiFetch<void>(`/api/v1/assets/${id}`, { method: 'DELETE' });
}
