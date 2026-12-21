package boets.be.nbts.forecasts.review;

/**
 * Which reviews to read; a null field does not filter.
 *
 * @param leagueId  - only the reviews of this league (all seasons)
 * @param outcome   - only the reviews with this outcome
 * @param minPoints - only the reviews of forecasts with at least this many points
 */
public record ReviewFilter(Integer leagueId, MatchOutcome outcome, Integer minPoints) {

    public static final ReviewFilter ALL = new ReviewFilter(null, null, null);
}
