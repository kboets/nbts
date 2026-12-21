package boets.be.nbts.forecasts.review;

import java.util.Collection;
import java.util.List;

public interface ForecastReviewRepositoryCustom {

    /**
     * Every round (of every league and season) that has at least one review, in no particular order.
     */
    List<ReviewedRound> findReviewedRounds();

    /**
     * All reviews of the given rounds, in no particular order.
     */
    List<ForecastReview> findByRounds(Collection<ReviewedRound> rounds);
}
