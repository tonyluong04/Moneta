import { apiFetch } from '@/lib/api';
import type {
  Asset,
  AssetCategory,
  CreateAssetRequest,
  RefreshPricesResponse,
  UpdateAssetRequest,
} from '@/types/asset';

/** GET /api/v1/assets/categories — the 8 seeded categories, in card order. */
export function fetchAssetCategories(): Promise<AssetCategory[]> {
  return apiFetch<AssetCategory[]>('/api/v1/assets/categories');
}

/** GET /api/v1/assets — every asset the user owns, ordered by category then name. */
export function fetchAssets(): Promise<Asset[]> {
  return apiFetch<Asset[]>('/api/v1/assets');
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
 * POST /api/v1/assets/refresh-prices — prices every live-priced holding the user
 * owns from the feed. No body, and no `priceSource` filter: the manage panel lists
 * shares and crypto together, so it refreshes both (5.5's pages send their own).
 */
export function refreshPrices(): Promise<RefreshPricesResponse> {
  return apiFetch<RefreshPricesResponse>('/api/v1/assets/refresh-prices', {
    method: 'POST',
  });
}

/** DELETE /api/v1/assets/{id} — 204, no body. */
export function deleteAsset(id: number): Promise<void> {
  return apiFetch<void>(`/api/v1/assets/${id}`, { method: 'DELETE' });
}
