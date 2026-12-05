package boets.be.nbts.results.domain;

/**
 * Key of persisted results and standings: the league and season, and the round that was current when they were fetched.
 */
record LeagueSeasonRoundId(int leagueId, int season, int currentRound) {
}
