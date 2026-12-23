package boets.be.nbts.forecasts.web;

import boets.be.nbts.forecasts.review.OutcomeCounts;
import boets.be.nbts.forecasts.review.RoundReviews;

import java.util.List;

/**
 * One reviewed round of every league, as the API returns it. See {@link RoundReviews} for the meaning of the fields.
 */
public record RoundReviewsResponse(int back, boolean hasOlder, List<LeagueRoundResponse> leagues) {

    public record LeagueRoundResponse(int leagueId, String leagueName, String countryCode, int season, int round,
                                      OutcomeCounts counts, List<ForecastReviewResponse> reviews,
                                      List<RoundReviews.SkippedRound> skippedRounds) {
    }

    static RoundReviewsResponse of(RoundReviews roundReviews) {
        return new RoundReviewsResponse(roundReviews.back(), roundReviews.hasOlder(), roundReviews.leagues().stream()
                .map(league -> new LeagueRoundResponse(league.leagueId(), league.leagueName(), league.countryCode(),
                        league.season(), league.round(), league.counts(),
                        league.reviews().stream().map(ForecastReviewResponse::of).toList(), league.skippedRounds()))
                .toList());
    }
}
