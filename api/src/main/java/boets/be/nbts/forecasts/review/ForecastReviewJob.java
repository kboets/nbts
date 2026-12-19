package boets.be.nbts.forecasts.review;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reviews the forecasts shortly after the application has started, and then regularly while it runs.
 * The application does not run all the time (it runs locally, when needed), so a fixed time of day would mostly be
 * missed. Every run reviews all forecasts not reviewed yet, so nothing is lost between runs; a run with nothing new to
 * review is cheap.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ForecastReviewJob {

    private final ForecastReviewService forecastReviewService;

    @Scheduled(initialDelayString = "${nbts.forecasts.review.initial-delay:1m}",
            fixedDelayString = "${nbts.forecasts.review.interval:3h}")
    void reviewForecasts() {
        log.info("[REVIEWS] Reviewing forecasts");
        forecastReviewService.reviewForecasts();
    }
}
