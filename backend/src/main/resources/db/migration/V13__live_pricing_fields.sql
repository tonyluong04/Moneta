-- Phase 5 live pricing: a share or coin is a ticker + quantity, valued as
-- quantity x last_live_price (PRD §4.3.3).

-- One provider (Yahoo Finance) prices shares and crypto, so ticker_symbol serves
-- both and a separate CoinGecko id has nothing to hold. Profit/loss is a non-goal,
-- so there is no cost basis to keep.
ALTER TABLE assets DROP COLUMN coin_id;
ALTER TABLE assets DROP COLUMN purchase_price;

-- 10 decimal places: fractions of a coin, and coins priced at fractions of a cent
-- (PRD §4.5.3). The same scale PriceService divides pence-quoted prices to.
ALTER TABLE assets ALTER COLUMN quantity TYPE NUMERIC(24, 10);
ALTER TABLE assets ALTER COLUMN last_live_price TYPE NUMERIC(24, 10);

-- the same values PriceService already refuses as Unavailable, and a holding of
-- nothing is not a holding
ALTER TABLE assets ADD CONSTRAINT assets_quantity_check CHECK (quantity > 0);
ALTER TABLE assets ADD CONSTRAINT assets_last_live_price_check CHECK (last_live_price > 0);

-- A row is valued one way or the other, never both. Which way is the category's
-- price_source, which a CHECK cannot read (another table), so AssetService enforces
-- that; this catches a service bug that would leave a row with two values.
ALTER TABLE assets ADD CONSTRAINT assets_one_valuation_check
    CHECK (manual_value IS NULL OR (ticker_symbol IS NULL AND quantity IS NULL));
