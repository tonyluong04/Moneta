-- Net worth snapshots (PRD §4.3.6), and the one flag they need to be FIRE-aware.
--
-- Everything else in the portfolio is recomputed from live rows on every read, so
-- the past exists nowhere until it is written down here: update a house's value
-- and what it was worth last March is gone. These rows are the app's only memory,
-- and the net worth chart (6.4) is drawn from them and nothing else.

-- Which categories drop out of the FIRE calculation (PRD §4.3.2: PPOR is
-- "manual value; toggle to exclude from FIRE calc"). A flag, not a name match:
-- the app decides by column — the same rule price_source follows above and tasks
-- 5.4/5.5 state — so 6.2 can total the home without ever comparing a category
-- name. Pinned here, once, where the preset was seeded in the first place.
-- User-created categories are FALSE: a category someone adds is not their house.
ALTER TABLE asset_categories ADD COLUMN is_ppor BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE asset_categories SET is_ppor = TRUE
    WHERE user_id IS NULL AND name = 'Property - PPOR';

CREATE TABLE net_worth_snapshots (
    id SERIAL PRIMARY KEY,
    user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,

    -- The date the figures are *about*, not when the row was written. A DATE, and
    -- not a timestamp, because 6.3 converts each snapshot at the rates of its own
    -- day and fx_rates.rate_date is a DATE too (PRD §4.5.2).
    --
    -- Grain is the day, not the month: PRD §4.3.6 gives two writers, a job on the
    -- 1st and a manual "Save Snapshot" the user can press any day, and a month
    -- grain would force the manual one to misdate itself to the 1st and so convert
    -- at the wrong day's rate. The monthly job is simply a snapshot that lands on
    -- the 1st, which needs no special case.
    snapshot_date DATE NOT NULL,

    -- All three totals are stored, including the derived one. net_worth is not
    -- total_assets - total_liabilities to the cent: PortfolioService rounds each of
    -- the three once from its own unrounded sum (PRD §4.5.3, HALF_EVEN), so
    -- round(A) - round(L) can differ from round(A - L). Storing all three records
    -- what the app actually showed that day rather than something recomputed from
    -- rounded parts.
    --
    -- NUMERIC(22,2): a settled display figure, already rounded to the currency's
    -- minor unit, unlike the 10-place live-price columns which hold quotes. 22
    -- digits because this sums every row the user owns, in a currency that may be
    -- VND (PRD §4.5.3).
    total_assets NUMERIC(22, 2) NOT NULL CHECK (total_assets >= 0),
    total_liabilities NUMERIC(22, 2) NOT NULL CHECK (total_liabilities >= 0),

    -- the only one of the four that may be negative
    net_worth NUMERIC(22, 2) NOT NULL,

    -- How much of total_assets was the home the user lives in, summed over the
    -- categories flagged is_ppor above. Nothing reads it until the FIRE toggle
    -- (6.5), and it is written from the start because it is the only one of these
    -- numbers that cannot be reconstructed afterwards: the toggle has to redraw
    -- *history*, and the moment the house's value is edited, what it was worth on a
    -- past snapshot_date is unrecoverable. Added in a later migration instead,
    -- every row written before it would be blank.
    --
    -- The invariant the CHECK below rests on: a snapshot always stores the **full**
    -- totals, whatever the user's FIRE toggle says. The toggle is a read-time view
    -- (net_worth - ppor_value), never a different thing to store — store it
    -- adjusted and flipping the switch would rewrite history instead of re-reading
    -- it, which is the whole bug this column exists to prevent.
    ppor_value NUMERIC(22, 2) NOT NULL DEFAULT 0 CHECK (ppor_value >= 0),

    -- The currency the totals were converted into at snapshot time (PRD §4.3.6).
    -- Without it, switching preferred currency would reconvert the past at today's
    -- rate and last March's net worth would move every time the market does. No
    -- default: 6.2 sets it from the user's preferred currency, so a row never
    -- silently becomes AUD. Which codes are accepted is @SupportedCurrency's job,
    -- not a CHECK — V12 dropped that pattern from users.preferred_currency.
    currency VARCHAR(3) NOT NULL,

    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    -- A same-date snapshot overwrites the first (6.2), so the row is mutable and
    -- carries both stamps like every other mutable table (V5, V8, V9). Without
    -- this one, created_at would still read as the first write and nothing would
    -- record when the figures standing in the row were actually computed.
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    -- The home is part of the assets it is carved out of, so under the invariant
    -- above it can never exceed them; the two are equal, never inverted, when the
    -- home is the only asset. Catches a 6.2 that sums the wrong rows into
    -- ppor_value, or one that stores FIRE-adjusted totals.
    CONSTRAINT net_worth_snapshots_ppor_within_assets_check CHECK (ppor_value <= total_assets)
);

-- One snapshot per user per date. This is what lets 6.2 treat a second save on a
-- date as an update of the first: a snapshot means "what I was worth on this
-- date", so a later computation of the same date is the truer one, and the
-- monthly job becomes idempotent — a retry or a double fire cannot duplicate.
-- No separate user_id index: every read is "this user's snapshots" and this index
-- already leads with that column.
CREATE UNIQUE INDEX ux_net_worth_snapshots_user_date
    ON net_worth_snapshots (user_id, snapshot_date);
