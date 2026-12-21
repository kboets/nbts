package boets.be.nbts.forecasts.web;

import boets.be.nbts.forecasts.review.ForecastReview;
import boets.be.nbts.forecasts.review.MatchOutcome;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A forecast review as the API returns it: the stored review with its key (league, season, round, team) flattened.
 * See {@link ForecastReview} for the meaning of the fields.
 */
public record ForecastReviewResponse(int leagueId, int season, int round, String leagueName, String countryCode,
                                     Integer matchId, LocalDate matchDate, String team, String opponent, boolean home,
                                     Integer teamRank, Integer opponentRank, int forecastPoints, Integer teamGoals,
                                     Integer opponentGoals, MatchOutcome outcome, Boolean success, Instant reviewedAt) {

    static ForecastReviewResponse of(ForecastReview review) {
        return new ForecastReviewResponse(review.id().leagueId(), review.id().season(), review.id().round(),
                review.leagueName(), review.countryCode(), review.matchId(), review.matchDate(), review.team(),
                review.opponent(), review.home(), review.teamRank(), review.opponentRank(), review.forecastPoints(),
                review.teamGoals(), review.opponentGoals(), review.outcome(), review.success(), review.reviewedAt());
    }
}
