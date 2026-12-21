package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;

/**
 * One stored forecast detail with the round (league, season and round) and league it belongs to.
 */
public record RoundForecastDetail(ForecastRound forecastRound, String leagueName, String countryCode,
                                  ForecastDetail forecastDetail) {
}
