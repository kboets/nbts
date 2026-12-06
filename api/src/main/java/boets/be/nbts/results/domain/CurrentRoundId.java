package boets.be.nbts.results.domain;

import java.time.LocalDate;

/**
 * Key of a persisted current round: the day it was fetched and the league it belongs to.
 *
 * @param date the day as ISO text (yyyy-MM-dd): stored as is, so it reads as the local day in MongoDB and does not
 *             depend on the time zone the application runs in
 */
record CurrentRoundId(String date, int leagueId) {

    static CurrentRoundId of(LocalDate date, int leagueId) {
        return new CurrentRoundId(date.toString(), leagueId);
    }
}
