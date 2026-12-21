package boets.be.nbts.forecasts.review;

/**
 * Identifies the review of the forecast of one team in a round: a forecast is reviewed only once.
 */
public record ForecastReviewId(int leagueId, int season, int round, String team) {
}
