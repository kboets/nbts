package boets.be.nbts.forecasts.review;

/**
 * Which reviews to read; a null field (other than the algorithm) does not filter.
 *
 * @param algorithm - only the reviews of forecasts calculated with this algorithm
 * @param leagueId  - only the reviews of this league (all seasons)
 * @param outcome   - only the reviews with this outcome
 * @param minPoints - only the reviews of forecasts with at least this many points
 */
public record ReviewFilter(String algorithm, Integer leagueId, MatchOutcome outcome, Integer minPoints) {
}
