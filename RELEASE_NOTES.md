# Release notes

The newest version comes first. To update, run `.\update.ps1` (see the
[README](README.md#updating-to-the-newest-release)).

## 1.4.0 (2026-12-26)

### Changed

- A league that you remove is no longer deleted from the database, but set
  inactive. It disappears from the selected leagues and gets no new forecasts.
- A removed league can be selected again under "Nieuwe competities". It then
  continues with the data of the current season.

### Database

- Migration V10 adds the column `active` to `leagues.league`. It runs when the
  API starts. All existing leagues start as active.
- Leagues that were removed in an earlier version are not restored. Select them
  again to add them.

## 1.3.1 (2026-12-25)

### Fixed

- Reviews of older rounds show the ranks of both teams again. When no standings
  are stored for the round, those of the closest round are used.

## 1.3.0 (2026-12-25)

### Added

- The missing forecasts of past rounds can be calculated on request, with
  `POST /nbts/api/forecasts/missing`. Only results from before the match are
  used, and existing forecasts are not changed. See the
  [README](README.md#missing-forecasts-of-past-rounds).

## 1.2.1 (2026-12-25)

### Fixed

- The magnifying glass of a selected league opens the results of that league,
  instead of the overview of all leagues.
- The results page shows when results are loading or could not be retrieved.

## 1.2.0 (2026-12-25)

### Added

- Forecasts show the rank of both teams, on the dashboard and on the forecasts
  page. Ranks missing in older forecasts are looked up in the stored standings.

### Changed

- The points for previous matches use the opponent's rank in the round of that
  match, or in the closest round with stored standings. Before, the standings of
  the round to forecast were used for every match. New forecasts can therefore
  get different points than before. Stored forecasts are not recalculated.

## 1.1.1 (2026-12-23)

### Added

- The reviews per round list the rounds that were skipped, because they had no
  forecast of at least 160 points.

### Fixed

- The API container uses the time zone Europe/Brussels, the same as local
  development, so dates are stored the same way.

## 1.1.0 (2026-12-23)

### Added

- `update.ps1` updates the app to the newest version, or to a version you
  choose. It backs up both databases first and keeps the last 5 backups.
- `NBTS_VERSION` in `.env` keeps the app on a fixed version.

### Changed

- The forecasts page is redesigned, with a tab for all leagues and a tab per
  league. Both have a filter on the minimum points and a button to show all
  forecasts.
- The release workflow opens or updates the pull request to `main` itself.

## 1.0.0 (2026-12-21)

### Added

- Forecast reviews: forecasts of at least 160 points are compared with the
  actual result once the match has been played. A forecast is successful when
  the team won; a draw or a loss is not.
- A reviews page with the results per round, per league and per number of points,
  including the success rate.
- Reviews are made shortly after the app starts and then every 3 hours. Each run
  catches up on all matches that were not reviewed yet.

### Changed

- The next round is forecasted as soon as the previous round has been played,
  even when the football API still reports the previous round as the current one.
- `[MAJOR]` in the title of a pull request makes a new major version.

### Database

- Migration V9 removes stored forecast events that can no longer be processed.
