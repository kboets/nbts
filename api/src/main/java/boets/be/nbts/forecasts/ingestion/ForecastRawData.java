package boets.be.nbts.forecasts.ingestion;

import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;

import java.util.List;

/**
 * @param standingsPerRound - all standings stored for the season, including those for the round to forecast; used to
 *                            rank the opponents of the previous matches
 */
public record ForecastRawData(ForecastLeague league, List<Result> results, List<RoundStandings> standingsPerRound,
                              int roundToForecast) {

    public ForecastRawData {
        // missing in event publications stored before this field existed
        standingsPerRound = standingsPerRound == null ? List.of() : standingsPerRound;
    }
}
