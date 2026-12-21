package boets.be.nbts.forecasts.web;

import boets.be.nbts.forecasts.review.ForecastReviewQueryService;
import boets.be.nbts.forecasts.review.ForecastReviewSummary;
import boets.be.nbts.forecasts.review.MatchOutcome;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The reviews of the forecasts: how the forecasts with at least 160 total points turned out.
 */
@RestController
@RequestMapping("/api/forecasts/reviews")
@AllArgsConstructor
@Slf4j
public class ForecastReviewController {

    private final ForecastReviewQueryService forecastReviewQueryService;

    /**
     * The reviews, most recent matches first.
     * The optional {@code leagueId} keeps only the reviews of that league (all seasons), the optional {@code outcome}
     * (WIN, DRAW, LOSS or NOT_PLAYED) only the reviews with that outcome.
     */
    @GetMapping
    public ResponseEntity<PagedModel<ForecastReviewResponse>> getReviews(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Integer leagueId,
            @RequestParam(required = false) MatchOutcome outcome) {
        log.debug("Getting forecast reviews, page: {}, size: {}, leagueId: {}, outcome: {}", page, size, leagueId, outcome);
        PageRequest pageRequest = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100));
        return ResponseEntity.ok(new PagedModel<>(forecastReviewQueryService
                .getReviews(leagueId, outcome, pageRequest).map(ForecastReviewResponse::of)));
    }

    /**
     * One reviewed round of every league. {@code back} 0 (the default) gives the most recent round of every league that
     * has reviews; 1 the reviewed round before that, and so on. {@code hasOlder} tells whether stepping further back
     * gives anything.
     */
    @GetMapping("/rounds")
    public ResponseEntity<RoundReviewsResponse> getRoundReviews(@RequestParam(defaultValue = "0") int back) {
        log.debug("Getting forecast reviews per round, back: {}", back);
        return ResponseEntity.ok(RoundReviewsResponse.of(forecastReviewQueryService.getRoundReviews(Math.max(back, 0))));
    }

    /**
     * How the reviewed forecasts turned out: the success rate in total, per league and per range of forecast points.
     */
    @GetMapping("/summary")
    public ResponseEntity<ForecastReviewSummary> getSummary() {
        log.debug("Getting forecast review summary");
        return ResponseEntity.ok(forecastReviewQueryService.getSummary());
    }
}
