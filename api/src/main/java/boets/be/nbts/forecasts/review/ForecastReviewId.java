package boets.be.nbts.forecasts.review;

/**
 * Identifies the review of the forecast of one team in a round by one algorithm: a forecast is reviewed only once.
 * MongoDB compares the fields of a key in order: changing their order makes the stored reviews unfindable.
 *
 * @param algorithm - the name of the algorithm the forecast is calculated with
 */
public record ForecastReviewId(String algorithm, int leagueId, int season, int round, String team) {
}
