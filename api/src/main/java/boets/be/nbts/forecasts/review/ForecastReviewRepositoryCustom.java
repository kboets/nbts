package boets.be.nbts.forecasts.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;

public interface ForecastReviewRepositoryCustom {

    /**
     * A page of the reviews that match the filter, in the order of the page request.
     */
    Page<ForecastReview> findReviews(ReviewFilter filter, Pageable pageable);

    /**
     * Every round (of every league and season) that has at least one review of the algorithm, in no particular order.
     */
    List<ReviewedRound> findReviewedRounds(String algorithm);

    /**
     * All reviews of the algorithm of the given rounds, in no particular order.
     */
    List<ForecastReview> findByRounds(String algorithm, Collection<ReviewedRound> rounds);

    /**
     * Delete all reviews of the algorithm.
     * @return the number of reviews deleted
     */
    long deleteByAlgorithm(String algorithm);
}
