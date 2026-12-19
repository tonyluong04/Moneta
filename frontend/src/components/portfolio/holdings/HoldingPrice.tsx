import { TriangleAlert } from 'lucide-react';
import { cn } from '@/lib/utils';
import {
  formatPricedAt,
  formatUnitPrice,
  isStale,
  isUnpriced,
  PRICE_FAILURE_LABEL,
  PRICE_FAILURE_MESSAGE,
  STALE_PRICE_LABEL,
} from '@/lib/pricing';
import type { Asset, PriceFailure } from '@/types/asset';

interface HoldingPriceProps {
  holding: Asset;
  /**
   * From the refresh last run on this page, if it could not price this holding.
   * Absent is not "fine" — it is also every row after a reload, which is why
   * staleness is checked too.
   */
  failure?: PriceFailure;
  /** The newest price on the page, which is what staleness is measured against. */
  freshestOnPage: string | null;
}

/**
 * The Price cell of a holdings row: the unit price, when it was taken, and —
 * PRD §4.3.7's graceful fallback — a warning when that price is all we have.
 *
 * Two signals land here and share one badge, so a row never shows two warnings
 * at once. A failure from the refresh just run wins, because it alone knows
 * *why*; otherwise an old price speaks only for its own age. The price itself
 * stays plainly legible either way: a failed refresh never empties a row, and
 * the figure is still the last true quote.
 */
export default function HoldingPrice({ holding, failure, freshestOnPage }: HoldingPriceProps) {
  const label = failure
    ? PRICE_FAILURE_LABEL[failure.reason]
    : isStale(holding, freshestOnPage)
      ? STALE_PRICE_LABEL
      : null;

  // the icon and the colour are decoration; the words carry the warning, and
  // where the reason is known the full sentence goes with them
  const badge = label && (
    <span className="block text-amber-700">
      <TriangleAlert aria-hidden="true" className="mr-1 inline size-3.5 align-[-2px]" />
      {label}
      {failure && <span className="sr-only"> — {PRICE_FAILURE_MESSAGE[failure.reason]}</span>}
    </span>
  );

  if (isUnpriced(holding)) {
    // never priced, so there is no last known price to fall back on and the
    // reason is all the cell can offer. It is worth more than "Not priced yet",
    // which sounds like something is still on its way: a mistyped ticker is
    // waiting for the user, not for the feed
    return (
      <span className="block text-sm">
        {badge || <span className="block text-gray-400 italic">Not priced yet</span>}
      </span>
    );
  }

  return (
    <>
      <span className="block text-sm text-gray-900">
        {formatUnitPrice(holding.lastLivePrice ?? 0, holding.currency)}
      </span>

      <span className="block text-xs">
        {badge}
        {holding.lastPriceUpdatedAt && (
          <span className={cn('block', label ? 'text-amber-700' : 'text-gray-500')}>
            {formatPricedAt(holding.lastPriceUpdatedAt)}
          </span>
        )}
      </span>
    </>
  );
}
