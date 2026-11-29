package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.List;

@Document(collection = "forecasts")
public record ForecastEntity(@Id ForecastRound id, List<Forecast> forecasts) {
}
