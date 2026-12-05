package boets.be.nbts.results.domain;

/**
 * Key of persisted results: the league and season, and the round that was current when they were fetched.
 */
record ResultsId(int leagueId, int season, int currentRound) {
}
