package boets.be.nbts.results.domain;

import java.time.LocalDate;

/**
 * Key of a persisted current round: the day it was fetched and the league it belongs to.
 */
record CurrentRoundId(LocalDate date, int leagueId) {
}
