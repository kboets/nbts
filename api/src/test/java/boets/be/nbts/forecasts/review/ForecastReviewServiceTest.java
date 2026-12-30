package boets.be.nbts.forecasts.review;

import boets.be.nbts.forecasts.domain.ForecastRepository;
import boets.be.nbts.forecasts.domain.RoundForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static boets.be.nbts.forecasts.review.ForecastReviewService.REVIEW_MIN_POINTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class ForecastReviewServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-19T06:00:00Z");
    private static final LocalDate MATCH_DATE = LocalDate.of(2026, 12, 13);

    private final ForecastRepository forecastRepository = mock(ForecastRepository.class);
    private final ForecastReviewRepository reviewRepository = mock(ForecastReviewRepository.class);
    private final ResultForecastApi resultForecastApi = mock(ResultForecastApi.class);
    private final ForecastReviewService service = new ForecastReviewService(forecastRepository, reviewRepository,
            resultForecastApi, Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofDays(30));

    @BeforeEach
    void setUp() {
        when(resultForecastApi.findStoredStandingsPerRound(anyInt(), anyInt()))
                .thenReturn(List.of(new RoundStandings(11, List.of(standing("Gent", 2), standing("Kortrijk", 15)))));
    }

    @Test
    void reviewsAHomeWinAsASuccess() {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 501));
        results(144, match(501, 11, "Gent", "Kortrijk", 3, 1, "FT"));

        List<ForecastReview> reviews = service.reviewForecasts();

        ForecastReview expected = new ForecastReview(new ForecastReviewId("initial", 144, 2026, 11, "Gent"), "Jupiler Pro League",
                "BE", 501, MATCH_DATE, "Gent", "Kortrijk", true, 2, 15, 180, 3, 1, MatchOutcome.WIN, true, NOW);
        assertThat(reviews).containsExactly(expected);
        verify(reviewRepository).save(expected);
    }

    @Test
    void reviewsAnAwayWinAsASuccessWithTheGoalsOfTheTeamFirst() {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Kortrijk", 170, 502));
        results(144, match(502, 11, "Kortrijk", "Gent", 0, 2, "FT"));

        ForecastReview review = service.reviewForecasts().getFirst();

        assertThat(review.home()).isFalse();
        assertThat(review.teamGoals()).isEqualTo(2);
        assertThat(review.opponentGoals()).isZero();
        assertThat(review.outcome()).isEqualTo(MatchOutcome.WIN);
        assertThat(review.success()).isTrue();
    }

    @Test
    void reviewsADrawAsAFail() {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Gent", 160, 503));
        results(144, match(503, 11, "Gent", "Kortrijk", 1, 1, "FT"));

        ForecastReview review = service.reviewForecasts().getFirst();

        assertThat(review.outcome()).isEqualTo(MatchOutcome.DRAW);
        assertThat(review.success()).isFalse();
    }

    @Test
    void reviewsALossAsAFail() {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Kortrijk", 200, 504));
        results(144, match(504, 11, "Kortrijk", "Gent", 2, 0, "FT"));

        ForecastReview review = service.reviewForecasts().getFirst();

        assertThat(review.outcome()).isEqualTo(MatchOutcome.LOSS);
        assertThat(review.success()).isFalse();
        assertThat(review.teamGoals()).isZero();
        assertThat(review.opponentGoals()).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANC", "ABD"})
    void reviewsACancelledOrAbandonedMatchAsNotPlayed(String status) {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 505));
        results(144, match(505, 11, "Gent", "Kortrijk", null, null, status));

        ForecastReview review = service.reviewForecasts().getFirst();

        assertThat(review.outcome()).isEqualTo(MatchOutcome.NOT_PLAYED);
        assertThat(review.success()).isNull();
        assertThat(review.teamGoals()).isNull();
        assertThat(review.opponentGoals()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"NS", "TBD", "PST", "1H", "HT", "2H"})
    void doesNotReviewAMatchThatHasNotBeenPlayedYet(String status) {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 506));
        results(144, match(506, 11, "Gent", "Kortrijk", null, null, status));

        assertThat(service.reviewForecasts()).isEmpty();
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void doesNotReviewAMatchWithoutStatus() {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 507));
        results(144, match(507, 11, "Gent", "Kortrijk", null, null, null));

        assertThat(service.reviewForecasts()).isEmpty();
    }

    @Test
    void reviewsAForecastOnlyOnce() {
        RoundForecastDetail detail = detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 508);
        forecasts(detail);
        when(reviewRepository.existsById(new ForecastReviewId("initial", 144, 2026, 11, "Gent"))).thenReturn(true);

        assertThat(service.reviewForecasts()).isEmpty();
        verifyNoInteractions(resultForecastApi);
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void reviewsTheForecastsOfEveryAlgorithm() {
        RoundForecastDetail initial = detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 508);
        forecasts(initial, new RoundForecastDetail(new ForecastRound("other", 11, 144, 2026), initial.leagueName(),
                initial.countryCode(), initial.forecastDetail()));
        when(reviewRepository.existsById(new ForecastReviewId("initial", 144, 2026, 11, "Gent"))).thenReturn(true);
        results(144, match(508, 11, "Gent", "Kortrijk", 2, 0, "FT"));

        assertThat(service.reviewForecasts()).extracting(ForecastReview::id)
                .containsExactly(new ForecastReviewId("other", 144, 2026, 11, "Gent"));
    }

    @Test
    void findsTheMatchOfAForecastWithoutMatchIdByRoundAndTeams() {
        // stored before the match id was kept; the same fixture in another round must not be taken
        forecasts(detail(144, 11, "Kortrijk", "Gent", "Kortrijk", 180, null));
        results(144,
                match(600, 3, "Kortrijk", "Gent", 0, 4, "FT"),
                match(601, 11, "Gent", "Kortrijk", 0, 1, "FT"),
                match(602, 11, "Kortrijk", "Gent", 2, 1, "FT"));

        ForecastReview review = service.reviewForecasts().getFirst();

        assertThat(review.matchId()).isEqualTo(602);
        assertThat(review.home()).isTrue();
        assertThat(review.outcome()).isEqualTo(MatchOutcome.WIN);
    }

    @Test
    void skipsAForecastWhoseMatchIsNotFound() {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 700));
        results(144, match(701, 11, "Gent", "Kortrijk", 1, 0, "FT"));

        assertThat(service.reviewForecasts()).isEmpty();
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void leavesTheRanksEmptyWhenTheyAreNotKnown() {
        when(resultForecastApi.findStoredStandingsPerRound(144, 2026))
                .thenReturn(List.of(new RoundStandings(11, List.of(standing("Gent", 2)))));
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 801),
                detail(144, 12, "Gent", "Antwerp", "Gent", 180, 802));
        results(144,
                match(801, 11, "Gent", "Kortrijk", 1, 0, "FT"),
                match(802, 12, "Gent", "Antwerp", 1, 0, "FT"));

        List<ForecastReview> reviews = service.reviewForecasts();

        assertThat(reviews).extracting(ForecastReview::teamRank, ForecastReview::opponentRank)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(2, null),
                        // no standings stored for round 12: those of the closest round
                        org.assertj.core.groups.Tuple.tuple(2, null));
    }

    @Test
    void keepsTheRanksOfTheForecast() {
        RoundForecastDetail forecast = detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 803);
        forecasts(new RoundForecastDetail(forecast.forecastRound(), forecast.leagueName(), forecast.countryCode(),
                forecast.forecastDetail().withRanks(4, 9)));
        results(144, match(803, 11, "Gent", "Kortrijk", 1, 0, "FT"));

        assertThat(service.reviewForecasts()).extracting(ForecastReview::teamRank, ForecastReview::opponentRank)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(4, 9));
        verify(resultForecastApi, never()).findStoredStandingsPerRound(anyInt(), anyInt());
    }

    @Test
    void looksUpTheStandingsOfALeagueOnlyOnce() {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 901),
                detail(144, 11, "Brugge", "Antwerp", "Brugge", 190, 902));
        results(144,
                match(901, 11, "Gent", "Kortrijk", 1, 0, "FT"),
                match(902, 11, "Brugge", "Antwerp", 2, 0, "FT"));

        assertThat(service.reviewForecasts()).hasSize(2);
        verify(resultForecastApi, times(1)).findStoredStandingsPerRound(144, 2026);
    }

    @Test
    void skipsALeagueWhoseResultsCannotBeRetrievedAndReviewsTheOthers() {
        forecasts(detail(144, 11, "Gent", "Kortrijk", "Gent", 180, 1001),
                detail(113, 20, "Malmo FF", "AIK", "Malmo FF", 180, 1002));
        when(resultForecastApi.getResultsForForecasting(144, 2026)).thenThrow(new IllegalStateException("API limit"));
        results(113, match(1002, 20, "Malmo FF", "AIK", 2, 0, "FT"));

        List<ForecastReview> reviews = service.reviewForecasts();

        assertThat(reviews).extracting(ForecastReview::team).containsExactly("Malmo FF");
    }

    @Test
    void asksOnlyForForecastsAboveTheThreshold() {
        forecasts();

        service.reviewForecasts();

        verify(forecastRepository).findForecastDetailsWithMinPoints(REVIEW_MIN_POINTS);
        assertThat(REVIEW_MIN_POINTS).isEqualTo(160);
    }

    @Test
    void reviewsAPlayedMatchHoweverLongAgoItWasPlayed() {
        LocalDate longAgo = LocalDate.of(2026, 8, 15);
        forecasts(detailOn(longAgo, 144, 3, "Gent", "Kortrijk", 301));
        results(144, matchOn(longAgo, 301, 3, "Gent", "Kortrijk", 2, 0, "FT"));

        List<ForecastReview> reviews = service.reviewForecasts();

        assertThat(reviews).singleElement().satisfies(review -> {
            assertThat(review.outcome()).isEqualTo(MatchOutcome.WIN);
            assertThat(review.success()).isTrue();
        });
    }

    @Test
    void checksAMatchThatIsNotPlayedAgainWhileItsDateIsWithinTheMaximumAge() {
        // today is 2026-12-19 and the maximum age is 30 days: 2026-11-19 is still within it
        LocalDate oldest = LocalDate.of(2026, 11, 19);
        forecasts(detailOn(oldest, 144, 11, "Gent", "Kortrijk", 1101));
        results(144, matchOn(oldest, 1101, 11, "Gent", "Kortrijk", null, null, "PST"));

        assertThat(service.reviewForecasts()).isEmpty();
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void reviewsAMatchThatIsStillNotPlayedAfterTheMaximumAgeAsNotPlayed() {
        LocalDate tooOld = LocalDate.of(2026, 11, 18);
        forecasts(detailOn(tooOld, 144, 11, "Kortrijk", "Gent", 1102));
        results(144, matchOn(tooOld, 1102, 11, "Kortrijk", "Gent", null, null, "PST"));

        List<ForecastReview> reviews = service.reviewForecasts();

        assertThat(reviews).singleElement().satisfies(review -> {
            assertThat(review.outcome()).isEqualTo(MatchOutcome.NOT_PLAYED);
            assertThat(review.success()).isNull();
            assertThat(review.teamGoals()).isNull();
            assertThat(review.opponentGoals()).isNull();
            assertThat(review.matchId()).isEqualTo(1102);
            assertThat(review.matchDate()).isEqualTo(tooOld);
            assertThat(review.teamRank()).isEqualTo(15);
            assertThat(review.opponentRank()).isEqualTo(2);
        });
        verify(reviewRepository).save(reviews.getFirst());
    }

    @Test
    void usesTheNewDateOfAPostponedMatch() {
        // forecast for 2026-11-01, but the match was moved to 2026-12-22: not played yet, so checked again later
        forecasts(detailOn(LocalDate.of(2026, 11, 1), 144, 11, "Gent", "Kortrijk", 1103));
        results(144, matchOn(LocalDate.of(2026, 12, 22), 1103, 11, "Gent", "Kortrijk", null, null, "NS"));

        assertThat(service.reviewForecasts()).isEmpty();
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void reviewsAForecastWhoseMatchIsNotFoundAsNotPlayedAfterTheMaximumAge() {
        forecasts(detailOn(LocalDate.of(2026, 11, 19), 144, 11, "Gent", "Kortrijk", 1104),
                detailOn(LocalDate.of(2026, 11, 18), 144, 10, "Brugge", "Antwerp", 1105));
        results(144);

        List<ForecastReview> reviews = service.reviewForecasts();

        assertThat(reviews).singleElement().satisfies(review -> {
            assertThat(review.team()).isEqualTo("Brugge");
            assertThat(review.outcome()).isEqualTo(MatchOutcome.NOT_PLAYED);
            assertThat(review.success()).isNull();
            assertThat(review.matchId()).isEqualTo(1105);
            assertThat(review.matchDate()).isEqualTo(LocalDate.of(2026, 11, 18));
            assertThat(review.home()).isTrue();
        });
    }

    private static Result matchOn(LocalDate date, int id, int round, String homeTeam, String awayTeam,
                                  Integer homeGoals, Integer awayGoals, String status) {
        boolean played = homeGoals != null && awayGoals != null;
        return new Result(id, "League", homeTeam, awayTeam, homeGoals, awayGoals, date, status,
                played && homeGoals > awayGoals, played && homeGoals < awayGoals, round, false);
    }

    private static RoundForecastDetail detailOn(LocalDate matchDate, int leagueId, int round, String team,
                                                String opponent, int matchId) {
        RoundForecastDetail detail = detail(leagueId, round, team, opponent, team, 180, matchId);
        ForecastDetail dated = new ForecastDetail(matchDate, team, team, opponent, 0, 0, 180, 0, 180, "<p></p>", matchId, null, null);
        return new RoundForecastDetail(detail.forecastRound(), detail.leagueName(), detail.countryCode(), dated);
    }

    private void forecasts(RoundForecastDetail... details) {
        when(forecastRepository.findForecastDetailsWithMinPoints(REVIEW_MIN_POINTS)).thenReturn(List.of(details));
    }

    private void results(int leagueId, Result... results) {
        when(resultForecastApi.getResultsForForecasting(leagueId, 2026)).thenReturn(List.of(results));
    }

    private static RoundForecastDetail detail(int leagueId, int round, String team, String opponent, String homeTeam,
                                              int totalPoints, Integer matchId) {
        ForecastDetail detail = new ForecastDetail(MATCH_DATE, homeTeam, team, opponent, 0, 0, totalPoints, 0,
                totalPoints, "<p></p>", matchId, null, null);
        String leagueName = leagueId == 144 ? "Jupiler Pro League" : "Allsvenskan";
        String countryCode = leagueId == 144 ? "BE" : "SE";
        return new RoundForecastDetail(new ForecastRound("initial", round, leagueId, 2026), leagueName, countryCode, detail);
    }

    private static Result match(int id, int round, String homeTeam, String awayTeam, Integer homeGoals,
                                Integer awayGoals, String status) {
        boolean played = homeGoals != null && awayGoals != null;
        return new Result(id, "League", homeTeam, awayTeam, homeGoals, awayGoals, MATCH_DATE, status,
                played && homeGoals > awayGoals, played && homeGoals < awayGoals, round, false);
    }

    private static Standing standing(String team, int rank) {
        return new Standing(144, 2026, rank, team, rank, 0, 0, 0, 0, 0, MATCH_DATE);
    }
}
