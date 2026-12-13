package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.models.ForecastRound;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ForecastRepository extends MongoRepository<ForecastEntity, ForecastRound>, ForecastRepositoryCustom {
}
