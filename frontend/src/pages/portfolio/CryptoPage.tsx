import HoldingsPage from '@/pages/portfolio/HoldingsPage';

/** /portfolio/crypto — the same holdings page, configured for CRYPTO. */
export default function CryptoPage() {
  return <HoldingsPage priceSource="CRYPTO" />;
}
