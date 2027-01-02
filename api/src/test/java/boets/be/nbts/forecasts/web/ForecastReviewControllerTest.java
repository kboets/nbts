package boets.be.nbts.forecasts.web;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithmService;
import boets.be.nbts.forecasts.review.ForecastReview;
import boets.be.nbts.forecasts.review.ForecastReviewId;
import boets.be.nbts.forecasts.review.ForecastReviewQueryService;
import boets.be.nbts.forecasts.review.ForecastReviewSummary;
import boets.be.nbts.forecasts.review.ForecastReviewSummary.LeagueSummary;
import boets.be.nbts.forecasts.review.ForecastReviewSummary.PointsRangeSummary;
import boets.be.nbts.forecasts.review.MatchOutcome;
import boets.be.nbts.forecasts.review.OutcomeCounts;
import boets.be.nbts.forecasts.review.ReviewFilter;
import boets.be.nbts.forecasts.review.RoundReviews;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@WebMvcTest(ForecastReviewController.class)
@AutoConfigureRestTestClient
class ForecastReviewControllerTest {

    @Autowired
    private RestTestClient restTestClient;

    @MockitoBean
    private ForecastReviewQueryService forecastReviewQueryService;

    @MockitoBean
    private ForecastAlgorithmService forecastAlgorithmService;

    @BeforeEach
    void useTheInitialAlgorithmByDefault() {
        when(forecastAlgorithmService.nameOrDefault(any())).thenAnswer(call ->
                call.getArgument(0) == null ? "initial" : call.getArgument(0));
    }

    @Test
    void returnsReviewsPaginatedAndFlattened() {
        ForecastReview review = new ForecastReview(new ForecastReviewId("initial", 144, 2026, 11, "Gent"), "Jupiler Pro League",
                "BE", 501, LocalDate.of(2026, 12, 13), "Gent", "Kortrijk", true, 2, 15, 180, 3, 1, MatchOutcome.WIN,
                true, Instant.parse("2026-12-19T06:00:00Z"));
        when(forecastReviewQueryService.getReviews(new ReviewFilter("initial", null, null, null), PageRequest.of(1, 5)))
                .thenReturn(new PageImpl<>(List.of(review), PageRequest.of(1, 5), 6));

        restTestClient.get().uri("/api/forecasts/reviews?page=1&size=5")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[0].leagueId").isEqualTo(144)
                .jsonPath("$.content[0].season").isEqualTo(2026)
                .jsonPath("$.content[0].round").isEqualTo(11)
                .jsonPath("$.content[0].leagueName").isEqualTo("Jupiler Pro League")
                .jsonPath("$.content[0].matchDate").isEqualTo("2026-12-13")
                .jsonPath("$.content[0].team").isEqualTo("Gent")
                .jsonPath("$.content[0].opponent").isEqualTo("Kortrijk")
                .jsonPath("$.content[0].teamRank").isEqualTo(2)
                .jsonPath("$.content[0].opponentRank").isEqualTo(15)
                .jsonPath("$.content[0].teamGoals").isEqualTo(3)
                .jsonPath("$.content[0].opponentGoals").isEqualTo(1)
                .jsonPath("$.content[0].outcome").isEqualTo("WIN")
                .jsonPath("$.content[0].success").isEqualTo(true)
                .jsonPath("$.content[0].id").doesNotExist()
                .jsonPath("$.page.number").isEqualTo(1)
                .jsonPath("$.page.totalElements").isEqualTo(6);
    }

    @Test
    void passesLeagueOutcomeAndPointsFiltersAndClampsThePageSize() {
        when(forecastReviewQueryService.getReviews(new ReviewFilter("other", 144, MatchOutcome.DRAW, 180), PageRequest.of(0, 100)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 100), 0));

        restTestClient.get().uri("/api/forecasts/reviews?page=-1&size=500&algorithm=other&leagueId=144&outcome=DRAW&minPoints=180")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.page.totalElements").isEqualTo(0);
    }

    @Test
    void rejectsAnUnknownOutcome() {
        restTestClient.get().uri("/api/forecasts/reviews?outcome=SOMETHING")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void returnsTheSummary() {
        OutcomeCounts counts = new OutcomeCounts(4, 3, 2, 1, 0, 1, new BigDecimal("66.7"));
        when(forecastReviewQueryService.getSummary("initial", null)).thenReturn(new ForecastReviewSummary(counts,
                List.of(new LeagueSummary(144, "Jupiler Pro League", "BE", counts)),
                List.of(new PointsRangeSummary(240, null, counts))));

        restTestClient.get().uri("/api/forecasts/reviews/summary")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.total.played").isEqualTo(3)
                .jsonPath("$.total.wins").isEqualTo(2)
                .jsonPath("$.total.successRate").isEqualTo(66.7)
                .jsonPath("$.perLeague[0].leagueName").isEqualTo("Jupiler Pro League")
                .jsonPath("$.perLeague[0].counts.notPlayed").isEqualTo(1)
                .jsonPath("$.perPointsRange[0].minPoints").isEqualTo(240)
                .jsonPath("$.perPointsRange[0].maxPoints").doesNotExist();
    }

    @Test
    void returnsOneReviewedRoundPerLeague() {
        ForecastReview review = new ForecastReview(new ForecastReviewId("initial", 144, 2026, 14, "Gent"), "Jupiler Pro League",
                "BE", 501, LocalDate.of(2026, 12, 13), "Gent", "Kortrijk", true, 2, 15, 180, 3, 1, MatchOutcome.WIN,
                true, Instant.parse("2026-12-19T06:00:00Z"));
        OutcomeCounts counts = new OutcomeCounts(1, 1, 1, 0, 0, 0, new BigDecimal("100.0"));
        when(forecastReviewQueryService.getRoundReviews("initial", 1)).thenReturn(new RoundReviews(1, true, List.of(
                new RoundReviews.LeagueRound(144, "Jupiler Pro League", "BE", 2026, 14, counts, List.of(review),
                        List.of(new RoundReviews.SkippedRound(2026, 15))))));

        restTestClient.get().uri("/api/forecasts/reviews/rounds?back=1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.back").isEqualTo(1)
                .jsonPath("$.hasOlder").isEqualTo(true)
                .jsonPath("$.leagues[0].leagueName").isEqualTo("Jupiler Pro League")
                .jsonPath("$.leagues[0].round").isEqualTo(14)
                .jsonPath("$.leagues[0].counts.successRate").isEqualTo(100.0)
                .jsonPath("$.leagues[0].reviews[0].team").isEqualTo("Gent")
                .jsonPath("$.leagues[0].reviews[0].round").isEqualTo(14)
                .jsonPath("$.leagues[0].skippedRounds[0].season").isEqualTo(2026)
                .jsonPath("$.leagues[0].skippedRounds[0].round").isEqualTo(15)
                .jsonPath("$.leagues[0].reviews[0].id").doesNotExist();
    }

    @Test
    void returnsTheMostRecentRoundsByDefaultAndNeverStepsForward() {
        when(forecastReviewQueryService.getRoundReviews("initial", 0)).thenReturn(new RoundReviews(0, false, List.of()));

        restTestClient.get().uri("/api/forecasts/reviews/rounds").exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.back").isEqualTo(0);
        restTestClient.get().uri("/api/forecasts/reviews/rounds?back=-2").exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.back").isEqualTo(0);
    }

    @Test
    void returnsTheSummaryOfTheForecastsWithAtLeastTheMinimumPoints() {
        OutcomeCounts counts = new OutcomeCounts(1, 1, 1, 0, 0, 0, new BigDecimal("100.0"));
        when(forecastReviewQueryService.getSummary("initial", 200)).thenReturn(new ForecastReviewSummary(counts, List.of(), List.of()));

        restTestClient.get().uri("/api/forecasts/reviews/summary?minPoints=200")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.total.wins").isEqualTo(1);
    }
}
