package boets.be.nbts.forecasts.review;

import boets.be.nbts.forecasts.domain.ForecastRepository;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.forecasts.review.ForecastReviewSummary.LeagueSummary;
import boets.be.nbts.forecasts.review.ForecastReviewSummary.PointsRangeSummary;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ForecastReviewQueryServiceTest {

    private static final PageRequest ORDERED_PAGE = PageRequest.of(1, 10, ForecastReviewQueryService.REVIEW_ORDER);

    private final ForecastReviewRepository repository = mock(ForecastReviewRepository.class);
    private final ForecastRepository forecastRepository = mock(ForecastRepository.class);
    private final ResultForecastApi resultForecastApi = mock(ResultForecastApi.class);
    private final ForecastReviewQueryService service =
            new ForecastReviewQueryService(repository, forecastRepository, resultForecastApi);

    @Test
    void looksUpMissingRanksInTheClosestStoredStandings() {
        ForecastReview stored = inRound(78, 2026, 7, "Mainz", 180, MatchOutcome.WIN);
        ForecastReview withoutRanks = stored.withRanks(null, null);
        roundsWithReviews(withoutRanks);
        ReviewFilter filter = new ReviewFilter("initial", null, null, null);
        when(repository.findReviews(filter, ORDERED_PAGE)).thenReturn(new PageImpl<>(List.of(withoutRanks)));
        when(resultForecastApi.findStoredStandingsPerRound(78, 2026)).thenReturn(List.of(
                new RoundStandings(12, List.of(standing("Mainz", 5), standing("Opponent", 14))),
                new RoundStandings(13, List.of(standing("Mainz", 6), standing("Opponent", 13)))));

        assertThat(service.getReviews(filter, ORDERED_PAGE).getContent()).containsExactly(stored.withRanks(5, 14));
        assertThat(service.getRoundReviews("initial", 0).leagues().getFirst().reviews()).containsExactly(stored.withRanks(5, 14));
    }

    private static Standing standing(String team, int rank) {
        return new Standing(78, 2026, rank, team, 0, 0, 0, 0, 0, 0, LocalDate.of(2026, 12, 1));
    }

    @Test
    void summarisesInTotalPerLeagueAndPerPointsRange() {
        when(repository.findAll()).thenReturn(List.of(
                review(144, "Jupiler Pro League", "BE", 165, MatchOutcome.WIN),
                review(144, "Jupiler Pro League", "BE", 179, MatchOutcome.DRAW),
                review(144, "Jupiler Pro League", "BE", 185, MatchOutcome.WIN),
                review(113, "Allsvenskan", "SE", 200, MatchOutcome.LOSS),
                review(113, "Allsvenskan", "SE", 260, MatchOutcome.NOT_PLAYED)));

        ForecastReviewSummary summary = service.getSummary("initial", null);

        assertThat(summary.total()).isEqualTo(new OutcomeCounts(5, 4, 2, 1, 1, 1, new BigDecimal("50.0")));
        assertThat(summary.perLeague()).containsExactly(
                new LeagueSummary(113, "Allsvenskan", "SE", new OutcomeCounts(2, 1, 0, 0, 1, 1, new BigDecimal("0.0"))),
                new LeagueSummary(144, "Jupiler Pro League", "BE",
                        new OutcomeCounts(3, 3, 2, 1, 0, 0, new BigDecimal("66.7"))));
        assertThat(summary.perPointsRange()).containsExactly(
                new PointsRangeSummary(160, 179, new OutcomeCounts(2, 2, 1, 1, 0, 0, new BigDecimal("50.0"))),
                new PointsRangeSummary(180, 199, new OutcomeCounts(1, 1, 1, 0, 0, 0, new BigDecimal("100.0"))),
                new PointsRangeSummary(200, 219, new OutcomeCounts(1, 1, 0, 0, 1, 0, new BigDecimal("0.0"))),
                new PointsRangeSummary(240, null, new OutcomeCounts(1, 0, 0, 0, 0, 1, null)));
    }

    @Test
    void summaryOfNoReviewsHasNoSuccessRate() {
        when(repository.findAll()).thenReturn(List.of());

        ForecastReviewSummary summary = service.getSummary("initial", null);

        assertThat(summary.total()).isEqualTo(new OutcomeCounts(0, 0, 0, 0, 0, 0, null));
        assertThat(summary.perLeague()).isEmpty();
        assertThat(summary.perPointsRange()).isEmpty();
    }

    @Test
    void summaryUsesTheNameOfTheMostRecentReviewOfALeague() {
        when(repository.findAll()).thenReturn(List.of(
                review(144, "Jupiler Pro League", "BE", 170, MatchOutcome.WIN, LocalDate.of(2026, 12, 13)),
                review(144, "First Division A", "BE", 170, MatchOutcome.WIN, LocalDate.of(2025, 12, 13))));

        assertThat(service.getSummary("initial", null).perLeague()).extracting(LeagueSummary::leagueName)
                .containsExactly("Jupiler Pro League");
    }

    @ParameterizedTest
    @CsvSource({"160,160", "179,160", "180,180", "239,220", "240,240", "500,240"})
    void pointsRangeStart(int points, int rangeStart) {
        assertThat(ForecastReviewQueryService.rangeStart(points)).isEqualTo(rangeStart);
    }

    @Test
    void returnsTheFilteredReviewsMostRecentFirst() {
        Page<ForecastReview> page = new PageImpl<>(List.of());
        ReviewFilter filter = new ReviewFilter("initial", 144, MatchOutcome.WIN, 180);
        when(repository.findReviews(filter, ORDERED_PAGE)).thenReturn(page);

        assertThat(service.getReviews(filter, PageRequest.of(1, 10, Sort.by("team")))).isEqualTo(page);
    }

    @Test
    void summarisesOnlyTheReviewsOfForecastsWithAtLeastTheMinimumPoints() {
        when(repository.findAll()).thenReturn(List.of(
                review(144, "Jupiler Pro League", "BE", 165, MatchOutcome.WIN),
                review(144, "Jupiler Pro League", "BE", 179, MatchOutcome.DRAW),
                review(144, "Jupiler Pro League", "BE", 180, MatchOutcome.WIN),
                review(113, "Allsvenskan", "SE", 175, MatchOutcome.LOSS)));

        ForecastReviewSummary summary = service.getSummary("initial", 180);

        assertThat(summary.total()).isEqualTo(new OutcomeCounts(1, 1, 1, 0, 0, 0, new BigDecimal("100.0")));
        assertThat(summary.perLeague()).extracting(LeagueSummary::leagueId).containsExactly(144);
        assertThat(summary.perPointsRange()).extracting(PointsRangeSummary::minPoints).containsExactly(180);
    }

    @Test
    void returnsTheMostRecentReviewedRoundOfEveryLeague() {
        roundsWithReviews(
                inRound(144, 2026, 14, "Gent", 170, MatchOutcome.WIN),
                inRound(144, 2026, 14, "Brugge", 200, MatchOutcome.LOSS),
                inRound(144, 2026, 13, "Genk", 180, MatchOutcome.WIN),
                inRound(78, 2026, 13, "Bayern", 220, MatchOutcome.DRAW),
                inRound(78, 2026, 11, "Dortmund", 190, MatchOutcome.WIN));

        RoundReviews latest = service.getRoundReviews("initial", 0);

        assertThat(latest.back()).isZero();
        assertThat(latest.hasOlder()).isTrue();
        assertThat(latest.leagues()).extracting(RoundReviews.LeagueRound::leagueId, RoundReviews.LeagueRound::round)
                .containsExactly(tuple(78, 13), tuple(144, 14));
        RoundReviews.LeagueRound jupiler = latest.leagues().get(1);
        assertThat(jupiler.leagueName()).isEqualTo("Jupiler Pro League");
        assertThat(jupiler.season()).isEqualTo(2026);
        assertThat(jupiler.reviews()).extracting(ForecastReview::team).containsExactly("Brugge", "Gent");
        assertThat(jupiler.counts()).isEqualTo(new OutcomeCounts(2, 2, 1, 0, 1, 0, new BigDecimal("50.0")));
    }

    @Test
    void stepsBackOneReviewedRoundPerLeagueSkippingRoundsWithoutReviews() {
        roundsWithReviews(
                inRound(144, 2026, 14, "Gent", 170, MatchOutcome.WIN),
                inRound(144, 2026, 13, "Genk", 180, MatchOutcome.WIN),
                inRound(78, 2026, 13, "Bayern", 220, MatchOutcome.DRAW),
                inRound(78, 2026, 11, "Dortmund", 190, MatchOutcome.WIN),
                inRound(78, 2026, 9, "Leipzig", 175, MatchOutcome.LOSS));

        RoundReviews oneBack = service.getRoundReviews("initial", 1);

        assertThat(oneBack.leagues()).extracting(RoundReviews.LeagueRound::leagueId, RoundReviews.LeagueRound::round)
                .containsExactly(tuple(78, 11), tuple(144, 13));
        assertThat(oneBack.hasOlder()).isTrue();

        RoundReviews twoBack = service.getRoundReviews("initial", 2);

        assertThat(twoBack.leagues()).extracting(RoundReviews.LeagueRound::leagueId, RoundReviews.LeagueRound::round)
                .containsExactly(tuple(78, 9));
        assertThat(twoBack.hasOlder()).isFalse();
    }

    @Test
    void listsThePlayedRoundsWithoutEnoughPointsWithTheReviewedRoundBeforeThem() {
        roundsWithReviews(
                inRound(144, 2026, 15, "Gent", 170, MatchOutcome.WIN),
                inRound(78, 2026, 13, "Bayern", 220, MatchOutcome.DRAW),
                inRound(78, 2026, 9, "Leipzig", 175, MatchOutcome.LOSS),
                inRound(78, 2025, 32, "Leipzig", 175, MatchOutcome.LOSS));
        // asked for rounds of which the last match was before today
        when(forecastRepository.findRoundsBelowPoints("initial", 160, LocalDate.now())).thenReturn(List.of(
                new ForecastRound("initial", 14, 78, 2026), new ForecastRound("initial", 11, 78, 2026), new ForecastRound("initial", 10, 78, 2026),
                new ForecastRound("initial", 8, 78, 2026), new ForecastRound("initial", 34, 78, 2025), new ForecastRound("initial", 12, 144, 2026)));

        assertThat(service.getRoundReviews("initial", 0).leagues())
                .extracting(RoundReviews.LeagueRound::round, RoundReviews.LeagueRound::skippedRounds)
                .containsExactly(tuple(13, List.of(skipped(2026, 14))), tuple(15, List.of()));
        assertThat(service.getRoundReviews("initial", 1).leagues())
                .extracting(RoundReviews.LeagueRound::round, RoundReviews.LeagueRound::skippedRounds)
                .containsExactly(tuple(9, List.of(skipped(2026, 10), skipped(2026, 11))));
        assertThat(service.getRoundReviews("initial", 2).leagues())
                .extracting(RoundReviews.LeagueRound::round, RoundReviews.LeagueRound::skippedRounds)
                .containsExactly(tuple(32, List.of(skipped(2025, 34), skipped(2026, 8))));
    }

    private static RoundReviews.SkippedRound skipped(int season, int round) {
        return new RoundReviews.SkippedRound(season, round);
    }

    @Test
    void stepsBackIntoThePreviousSeason() {
        roundsWithReviews(
                inRound(144, 2026, 2, "Gent", 170, MatchOutcome.WIN),
                inRound(144, 2025, 30, "Genk", 180, MatchOutcome.LOSS));

        assertThat(service.getRoundReviews("initial", 1).leagues())
                .extracting(RoundReviews.LeagueRound::season, RoundReviews.LeagueRound::round)
                .containsExactly(tuple(2025, 30));
    }

    @Test
    void returnsNoLeaguesWhenSteppingBackPastAllReviewedRounds() {
        roundsWithReviews(inRound(144, 2026, 14, "Gent", 170, MatchOutcome.WIN));

        RoundReviews tooFarBack = service.getRoundReviews("initial", 1);

        assertThat(tooFarBack.leagues()).isEmpty();
        assertThat(tooFarBack.hasOlder()).isFalse();
        verify(repository).findByRounds("initial", List.of());
    }

    @Test
    void summarizesOnlyTheReviewsOfTheAlgorithm() {
        when(repository.findAll()).thenReturn(List.of(review(144, "Jupiler Pro League", "BE", 170, MatchOutcome.WIN)));

        assertThat(service.getSummary("initial", null).perLeague()).hasSize(1);
        assertThat(service.getSummary("other", null).perLeague()).isEmpty();
    }

    private void roundsWithReviews(ForecastReview... reviews) {
        List<ForecastReview> all = List.of(reviews);
        when(repository.findReviewedRounds("initial")).thenReturn(all.stream().map(ReviewedRound::of).distinct().toList());
        when(repository.findByRounds(eq("initial"), anyCollection())).thenAnswer(invocation -> {
            Collection<ReviewedRound> rounds = invocation.getArgument(1);
            return all.stream().filter(review -> rounds.contains(ReviewedRound.of(review))).toList();
        });
    }

    private static String leagueName(int leagueId) {
        return leagueId == 78 ? "Bundesliga" : "Jupiler Pro League";
    }

    private static ForecastReview inRound(int leagueId, int season, int round, String team, int points,
                                          MatchOutcome outcome) {
        boolean played = outcome != MatchOutcome.NOT_PLAYED;
        return new ForecastReview(new ForecastReviewId("initial", leagueId, season, round, team), leagueName(leagueId), "BE",
                round, LocalDate.of(season, 12, 13), team, "Opponent", true, 1, 10, points,
                played ? 1 : null, played ? 0 : null, outcome, played ? outcome == MatchOutcome.WIN : null,
                Instant.parse("2026-12-19T06:00:00Z"));
    }

    private static ForecastReview review(int leagueId, String leagueName, String countryCode, int points,
                                         MatchOutcome outcome) {
        return review(leagueId, leagueName, countryCode, points, outcome, LocalDate.of(2026, 12, 13));
    }

    private static ForecastReview review(int leagueId, String leagueName, String countryCode, int points,
                                         MatchOutcome outcome, LocalDate matchDate) {
        boolean played = outcome != MatchOutcome.NOT_PLAYED;
        return new ForecastReview(new ForecastReviewId("initial", leagueId, 2026, 11, "Team " + points), leagueName, countryCode,
                1000 + points, matchDate, "Team " + points, "Opponent", true, 1, 10, points,
                played ? 1 : null, played ? 0 : null, outcome, played ? outcome == MatchOutcome.WIN : null,
                Instant.parse("2026-12-19T06:00:00Z"));
    }
}
