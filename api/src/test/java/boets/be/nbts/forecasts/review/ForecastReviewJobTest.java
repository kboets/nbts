package boets.be.nbts.forecasts.review;

import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ForecastReviewJobTest {

    @Test
    void reviewsTheForecasts() {
        ForecastReviewService service = mock(ForecastReviewService.class);

        new ForecastReviewJob(service).reviewForecasts();

        verify(service).reviewForecasts();
    }

    @Test
    void runsAMinuteAfterStartupAndThenEveryThreeHoursByDefault() throws NoSuchMethodException {
        Scheduled scheduled = ForecastReviewJob.class.getDeclaredMethod("reviewForecasts").getAnnotation(Scheduled.class);

        assertThat(scheduled.cron()).isEmpty();
        assertThat(scheduled.initialDelayString()).isEqualTo("${nbts.forecasts.review.initial-delay:1m}");
        assertThat(scheduled.fixedDelayString()).isEqualTo("${nbts.forecasts.review.interval:3h}");
    }
}
