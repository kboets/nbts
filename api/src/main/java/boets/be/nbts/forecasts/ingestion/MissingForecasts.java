package boets.be.nbts.forecasts.ingestion;

import java.util.List;

/**
 * The outcome of calculating the missing forecasts of a league.
 * @param calculatedRounds - the rounds that missed the forecast of at least one algorithm, now calculated and stored
 * @param skippedRounds    - the rounds with a missing forecast for which too few results were available
 * @param error            - why the league could not be handled (completely), or null
 */
public record MissingForecasts(int leagueId, String leagueName, int season, List<Integer> calculatedRounds,
                               List<Integer> skippedRounds, String error) {
}
