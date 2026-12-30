package boets.be.nbts.forecasts.domain.models;

/**
 * Identifies the forecast of a round: every algorithm has its own forecast of the same round.
 * MongoDB compares the fields of a key in order: changing their order makes the stored forecasts unfindable.
 *
 * @param algorithm - the name of the algorithm the forecast is calculated with
 */
public record ForecastRound(String algorithm, int round, int leagueId, int season) {
}
