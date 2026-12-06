package boets.be.nbts.results.domain;

/**
 * Key of persisted results and standings: league, season and round.
 * For results it is the round the matches belong to; for standings the round that was current when they were fetched.
 */
record LeagueSeasonRoundId(int leagueId, int season, int round) {
}
