import { useState } from 'react';
import { toast } from 'sonner';
import { refreshPrices } from '@/lib/assetApi';
import { PRICE_FAILURE_MESSAGE } from '@/lib/pricing';
import type { PriceFailure, PriceSource } from '@/types/asset';

/**
 * The Refresh Live Prices button, wherever it appears: the call, the busy flag
 * and the report of what came back.
 *
 * Two places ask for the same thing — the manage panel refreshes everything, a
 * holdings page refreshes only its own `priceSource` (PRD §4.3.4) — so the
 * counting and the wording live here rather than in both.
 *
 * `onRefreshed` reloads whatever the caller is showing. The response's `assets`
 * covers only the live-priced rows it touched, so no caller patches its list
 * from it; it is read for the count alone.
 *
 * The failures are kept rather than only toasted, so the caller can mark the
 * rows they name (PRD §4.3.7). They describe the last run in this session only:
 * nothing persists them, so a reload leaves the rows to the staleness of their
 * own timestamps.
 */
export function useRefreshPrices(onRefreshed: () => Promise<void> | void, priceSource?: PriceSource) {
  const [refreshing, setRefreshing] = useState(false);
  const [failures, setFailures] = useState<PriceFailure[]>([]);

  async function refresh() {
    setRefreshing(true);
    try {
      const { assets, failures } = await refreshPrices(priceSource);
      await onRefreshed();
      // the new verdict replaces the last one wholesale, so a row priced this
      // time loses the warning the last attempt gave it. Only on success: if the
      // call itself fails nothing was repriced, and every warning still stands
      setFailures(failures);

      const priced = assets.length - failures.length;
      if (failures.length === 0) {
        toast.success(`Priced ${priced} ${priced === 1 ? 'holding' : 'holdings'}`);
      } else {
        // name every holding that missed out, and why: an unknown ticker is the
        // user's own typo to fix, the other reasons are ours
        toast.warning(`Priced ${priced} of ${assets.length} holdings`, {
          description: (
            <ul>
              {failures.map((failure) => (
                <li key={failure.assetId}>
                  {failure.tickerSymbol}: {PRICE_FAILURE_MESSAGE[failure.reason]}
                </li>
              ))}
            </ul>
          ),
        });
      }
    } catch (error) {
      toast.error(error instanceof Error ? error.message : 'Could not refresh prices');
    } finally {
      setRefreshing(false);
    }
  }

  return { refreshing, refresh, failures };
}
