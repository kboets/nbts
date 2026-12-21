package boets.be.nbts.forecasts.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ForecastReviewRepository extends MongoRepository<ForecastReview, ForecastReviewId>,
        ForecastReviewRepositoryCustom {

    Page<ForecastReview> findByIdLeagueId(int leagueId, Pageable pageable);

    Page<ForecastReview> findByOutcome(MatchOutcome outcome, Pageable pageable);

    Page<ForecastReview> findByIdLeagueIdAndOutcome(int leagueId, MatchOutcome outcome, Pageable pageable);
}
