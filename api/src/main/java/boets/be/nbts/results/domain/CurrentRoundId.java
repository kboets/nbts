package boets.be.nbts.results.domain;

import java.time.LocalDate;

/**
 * Key of a persisted current round: the day it was fetched, and the league and season it belongs to.
 * The season is part of the key, so looking up the round of another season of a league (e.g. to review the forecasts
 * of a previous season) does not take the place of the current season's round of that day.
 *
 * @param date the day as ISO text (yyyy-MM-dd): stored as is, so it reads as the local day in MongoDB and does not
 *             depend on the time zone the application runs in
 */
record CurrentRoundId(String date, int leagueId, int season) {

    static CurrentRoundId of(LocalDate date, int leagueId, int season) {
        return new CurrentRoundId(date.toString(), leagueId, season);
    }
}
