import { Link } from 'react-router-dom';
import { Card } from '@/components/ui/card';
import PercentRing from '@/components/portfolio/PercentRing';
import { formatCurrency } from '@/lib/format';
import { PRICE_SOURCE_CONFIG } from '@/lib/pricing';
import { cn } from '@/lib/utils';
import type { AssetCategoryTotal } from '@/types/portfolio';

interface CategoryCardProps {
  category: AssetCategoryTotal;
  totalAssets: number;
  currency: string;
}

/**
 * One asset category: its share of total assets as a ring, then name, subtitle
 * and value. Shares and Crypto open their holdings page (PRD §4.3.1); the other
 * six are not links. Which is which comes off price_source, never off the name.
 */
export default function CategoryCard({ category, totalAssets, currency }: CategoryCardProps) {
  // the zero guard sits beside the percentage, per the consistency rules
  const percent = totalAssets > 0 ? (category.total / totalAssets) * 100 : 0;
  // only the live-priced categories have a page of their own to open
  const holdingsPage = category.priceSource
    ? PRICE_SOURCE_CONFIG[category.priceSource].holdingsPath
    : null;

  const card = (
    <Card
      className={cn(
        'flex h-full flex-col items-center gap-3 p-5 text-center border-gray-200 shadow-sm',
        holdingsPage && 'transition-colors hover:border-teal-300 hover:bg-teal-50/40',
      )}
    >
      <PercentRing percent={percent} />
      <div className="flex-1">
        <h2 className="text-sm font-semibold text-gray-900">{category.name}</h2>
        {category.description && (
          <p className="mt-1 text-xs text-gray-500">{category.description}</p>
        )}
      </div>
      <p className="text-base font-medium text-gray-900 tabular-nums">
        {formatCurrency(category.total, currency, { wholeUnits: true })}
      </p>
    </Card>
  );

  return holdingsPage ? (
    <Link to={holdingsPage} aria-label={`View ${category.name} holdings`}>
      {card}
    </Link>
  ) : (
    card
  );
}
