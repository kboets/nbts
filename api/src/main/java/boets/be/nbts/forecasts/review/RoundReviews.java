package boets.be.nbts.forecasts.review;

import java.util.List;

/**
 * One reviewed round of every league: the most recent one, or one further back in time.
 *
 * @param back     - how many reviewed rounds back in time: 0 is the most recent reviewed round of every league
 * @param hasOlder - true when at least one league has a reviewed round further back (back + 1)
 * @param leagues  - the selected round of every league that has that many reviewed rounds, ordered by league name
 */
public record RoundReviews(int back, boolean hasOlder, List<LeagueRound> leagues) {

    /**
     * The reviews of one round of a league.
     *
     * @param counts  - how the reviews of this round turned out
     * @param reviews - ordered by forecast points, highest first
     * @param skippedRounds - the played rounds between this round and the next reviewed one (or, for the most recent
     *                reviewed round, after it) without a forecast that has enough points to review, oldest first
     */
    public record LeagueRound(int leagueId, String leagueName, String countryCode, int season, int round,
                              OutcomeCounts counts, List<ForecastReview> reviews, List<SkippedRound> skippedRounds) {
    }

    /**
     * A forecasted and played round without reviews.
     */
    public record SkippedRound(int season, int round) {
    }
}
