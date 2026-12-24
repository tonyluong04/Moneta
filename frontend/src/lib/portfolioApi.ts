import { apiFetch } from '@/lib/api';
import type { PortfolioSummary } from '@/types/portfolio';
import type { NetWorthReport, NetWorthSnapshot } from '@/types/report';

/** GET /api/v1/portfolio/summary — the hero totals and one total per asset category. */
export function fetchPortfolioSummary(): Promise<PortfolioSummary> {
  return apiFetch<PortfolioSummary>('/api/v1/portfolio/summary');
}

/** GET /api/v1/reports/networth — every snapshot, oldest first, for the net worth line. */
export function fetchNetWorthHistory(): Promise<NetWorthReport> {
  return apiFetch<NetWorthReport>('/api/v1/reports/networth');
}

/**
 * POST /api/v1/snapshots — freeze today's net worth. Pressing it twice in a day
 * rewrites the same row rather than adding one, so it is safe to repeat.
 */
export function saveSnapshot(): Promise<NetWorthSnapshot> {
  return apiFetch<NetWorthSnapshot>('/api/v1/snapshots', { method: 'POST' });
}
