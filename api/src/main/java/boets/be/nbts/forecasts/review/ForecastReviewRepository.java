package boets.be.nbts.forecasts.review;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface ForecastReviewRepository extends MongoRepository<ForecastReview, ForecastReviewId>,
        ForecastReviewRepositoryCustom {
}
