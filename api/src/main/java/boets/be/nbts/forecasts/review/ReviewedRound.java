package boets.be.nbts.forecasts.review;

import java.util.Comparator;

/**
 * A round of a league that has at least one review.
 */
public record ReviewedRound(int leagueId, int season, int round) {

    /** The most recent round first: by season, then by round. */
    static final Comparator<ReviewedRound> MOST_RECENT_FIRST = Comparator.comparingInt(ReviewedRound::season)
            .thenComparingInt(ReviewedRound::round).reversed();

    static ReviewedRound of(ForecastReview review) {
        return new ReviewedRound(review.id().leagueId(), review.id().season(), review.id().round());
    }
}
