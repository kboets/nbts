package boets.be.nbts.forecasts.ingestion;

import java.util.List;

public record ForecastCollectedEvent(List<ForecastRawData> forecastRawData) {
}
