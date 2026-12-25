package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;

import java.util.List;

/**
 * One stored forecast detail with the round (league, season and round) and league it belongs to.
 */
public record RoundForecastDetail(ForecastRound forecastRound, String leagueName, String countryCode,
                                  ForecastDetail forecastDetail) {

    /** A forecast with only the given detail, for this league and round. */
    Forecast toForecast(ForecastDetail detail) {
        return new Forecast(leagueName, countryCode, forecastRound.round(), List.of(detail));
    }
}
