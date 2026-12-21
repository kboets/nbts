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
     * Every round (of every league and season) that has at least one review, in no particular order.
     */
    List<ReviewedRound> findReviewedRounds();

    /**
     * All reviews of the given rounds, in no particular order.
     */
    List<ForecastReview> findByRounds(Collection<ReviewedRound> rounds);
}
