-- A league that is removed in the frontend is no longer deleted, but set inactive.
-- This differs from "current", which tells whether the season of the league is still running.
ALTER TABLE leagues.league
ADD COLUMN IF NOT EXISTS active BOOLEAN NOT NULL DEFAULT TRUE;
