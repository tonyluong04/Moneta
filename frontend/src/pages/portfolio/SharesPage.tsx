import HoldingsPage from '@/pages/portfolio/HoldingsPage';

/** /portfolio/shares — the holdings page configured for STOCK (PRD §4.3.4). */
export default function SharesPage() {
  return <HoldingsPage priceSource="STOCK" />;
}
