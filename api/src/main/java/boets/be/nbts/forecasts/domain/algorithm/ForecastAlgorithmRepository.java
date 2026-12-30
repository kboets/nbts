package boets.be.nbts.forecasts.domain.algorithm;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface ForecastAlgorithmRepository extends MongoRepository<ForecastAlgorithm, String> {
}
