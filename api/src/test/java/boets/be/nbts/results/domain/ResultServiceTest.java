package boets.be.nbts.results.domain;

import boets.be.nbts.config.NbtsCacheConfiguration;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.web.ResultClient;
import boets.be.nbts.results.web.RoundClient;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig
@ContextConfiguration(classes = {ResultService.class, RoundService.class, NbtsCacheConfiguration.class})
class ResultServiceTest {

    @Autowired
    private ResultService resultService;

    @MockitoBean
    private ResultClient resultClientService;

    @MockitoBean
    private RoundClient roundClientService;

    @MockitoBean
    private CurrentRoundRepository currentRoundRepository;

    @MockitoBean
    private ResultsRepository resultsRepository;

    private static Result result(int round, boolean current) {
        return new Result(1494118, "Allsvenskan", "Hammarby FF", "Mjallby AIF", 3, 0,
                LocalDate.of(2026, 4, 4), "FT", true, false, round, current);
    }

    private static Result notStarted(int round, LocalDate matchDate) {
        return new Result(1494130, "Allsvenskan", "AIK", "Malmo FF", null, null,
                matchDate, "NS", false, false, round, false);
    }

    /**
     * Round stored a moment ago.
     */
    private static ResultsEntity stored(int leagueId, int round, List<Result> results) {
        return stored(leagueId, round, results, Instant.now());
    }

    private static ResultsEntity stored(int leagueId, int round, List<Result> results, Instant fetchedAt) {
        return new ResultsEntity(new LeagueSeasonRoundId(leagueId, 2026, round), results, fetchedAt);
    }

    /**
     * Verifies the saved rounds and their results, all with the same fetch time of the current call.
     */
    @SuppressWarnings("unchecked")
    private void verifySaved(Instant before, ResultsEntity... expected) {
        ArgumentCaptor<List<ResultsEntity>> saved = ArgumentCaptor.forClass(List.class);
        verify(resultsRepository).saveAll(saved.capture());
        assertThat(saved.getValue())
                .usingRecursiveFieldByFieldElementComparatorIgnoringFields("fetchedAt")
                .containsExactly(expected);
        assertThat(saved.getValue()).extracting(ResultsEntity::fetchedAt)
                .allSatisfy(fetchedAt -> assertThat(fetchedAt).isBetween(before, Instant.now()))
                .containsOnly(saved.getValue().getFirst().fetchedAt());
    }

    @Test
    void getResultsByLeagueAndSeason_shouldReturnStoredResultsOfAllRoundsWhenCurrentRoundIsStored() {
        when(roundClientService.getRoundByLeagueAndSeason(300, 2026)).thenReturn(6);
        Result round5 = result(5, false);
        Result round6 = result(6, true);
        Result round7 = notStarted(7, LocalDate.now().plusDays(7));
        // stored rounds come back in any order; results are returned ordered by round
        when(resultsRepository.findByLeagueIdAndSeason(300, 2026)).thenReturn(List.of(
                stored(300, 7, List.of(round7)),
                stored(300, 5, List.of(round5)),
                stored(300, 6, List.of(round6))));

        List<Result> results = resultService.getResultsByLeagueAndSeason(300, 2026);

        assertThat(results).containsExactly(round5, round6, round7);
        verify(resultClientService, never()).getResultsByLeagueAndSeason(anyInt(), anyInt());
        verify(resultsRepository, never()).saveAll(any());
    }

    @Test
    void getResultsByLeagueAndSeason_shouldUseStoredResultsWhenNotStartedMatchesAreTodayOrLater() {
        when(roundClientService.getRoundByLeagueAndSeason(303, 2026)).thenReturn(6);
        // a match of the current round played later today, and a future round with a past date (postponed into the future round)
        List<ResultsEntity> storedRounds = List.of(
                stored(303, 6, List.of(notStarted(6, LocalDate.now())), Instant.now().minus(Duration.ofDays(1))),
                stored(303, 7, List.of(notStarted(7, LocalDate.now().minusDays(1))), Instant.now().minus(Duration.ofDays(1))));
        when(resultsRepository.findByLeagueIdAndSeason(303, 2026)).thenReturn(storedRounds);

        resultService.getResultsByLeagueAndSeason(303, 2026);

        verify(resultClientService, never()).getResultsByLeagueAndSeason(anyInt(), anyInt());
    }

    @Test
    void getResultsByLeagueAndSeason_shouldFetchAgainWhenStoredMatchOfPastRoundIsNotStartedAfterItsDate() {
        when(roundClientService.getRoundByLeagueAndSeason(304, 2026)).thenReturn(6);
        // fetched longer ago than the overdue refresh interval (3h)
        Instant fourHoursAgo = Instant.now().minus(Duration.ofHours(4));
        when(resultsRepository.findByLeagueIdAndSeason(304, 2026)).thenReturn(List.of(
                stored(304, 5, List.of(notStarted(5, LocalDate.now().minusDays(1))), fourHoursAgo),
                stored(304, 6, List.of(result(6, true)), fourHoursAgo)));
        List<Result> fetchedResults = List.of(result(5, false), result(6, false));
        List<Result> markedResults = List.of(result(5, false), result(6, true));
        when(resultClientService.getResultsByLeagueAndSeason(304, 2026)).thenReturn(fetchedResults);
        when(resultClientService.markCurrentRound(fetchedResults, 6)).thenReturn(markedResults);
        Instant before = Instant.now();

        List<Result> results = resultService.getResultsByLeagueAndSeason(304, 2026);

        assertThat(results).isEqualTo(markedResults);
        verifySaved(before,
                stored(304, 5, List.of(result(5, false))),
                stored(304, 6, List.of(result(6, true))));
    }

    @Test
    void getResultsByLeagueAndSeason_shouldUseStoredResultsWithOverdueMatchFetchedWithinRefreshInterval() {
        when(roundClientService.getRoundByLeagueAndSeason(305, 2026)).thenReturn(6);
        // the overdue match is still NS, but the results were fetched only an hour ago (refresh interval is 3h)
        Instant anHourAgo = Instant.now().minus(Duration.ofHours(1));
        Result overdue = notStarted(5, LocalDate.now().minusDays(1));
        when(resultsRepository.findByLeagueIdAndSeason(305, 2026)).thenReturn(List.of(
                stored(305, 5, List.of(overdue), anHourAgo),
                stored(305, 6, List.of(result(6, true)), anHourAgo)));

        List<Result> results = resultService.getResultsByLeagueAndSeason(305, 2026);

        assertThat(results).containsExactly(overdue, result(6, true));
        verify(resultClientService, never()).getResultsByLeagueAndSeason(anyInt(), anyInt());
    }

    @Test
    void getResultsByLeagueAndSeason_shouldFetchAgainForOverdueMatchStoredWithoutFetchTime() {
        when(roundClientService.getRoundByLeagueAndSeason(306, 2026)).thenReturn(6);
        // results stored before the fetch time was recorded
        when(resultsRepository.findByLeagueIdAndSeason(306, 2026)).thenReturn(List.of(
                stored(306, 5, List.of(notStarted(5, LocalDate.now().minusDays(1))), null),
                stored(306, 6, List.of(result(6, true)), null)));
        List<Result> fetchedResults = List.of(result(5, false), result(6, true));
        when(resultClientService.getResultsByLeagueAndSeason(306, 2026)).thenReturn(fetchedResults);
        when(resultClientService.markCurrentRound(fetchedResults, 6)).thenReturn(fetchedResults);

        resultService.getResultsByLeagueAndSeason(306, 2026);

        verify(resultClientService).getResultsByLeagueAndSeason(306, 2026);
    }

    @Test
    void getResultsByLeagueAndSeason_shouldFetchAndStoreAllRoundsWhenCurrentRoundNotStored() {
        when(roundClientService.getRoundByLeagueAndSeason(301, 2026)).thenReturn(6);
        // only an older round is stored
        when(resultsRepository.findByLeagueIdAndSeason(301, 2026)).thenReturn(List.of(
                stored(301, 5, List.of(result(5, true)))));
        List<Result> fetchedResults = List.of(result(5, false), result(6, false));
        Result round5First = result(5, false);
        Result round6 = result(6, true);
        Result round5Second = new Result(1494120, "Allsvenskan", "AIK", "Malmo FF", 1, 1,
                LocalDate.of(2026, 3, 29), "FT", false, false, 5, false);
        Result round7 = notStarted(7, LocalDate.now().plusDays(7));
        List<Result> markedResults = List.of(round5First, round6, round5Second, round7);
        when(resultClientService.getResultsByLeagueAndSeason(301, 2026)).thenReturn(fetchedResults);
        when(resultClientService.markCurrentRound(fetchedResults, 6)).thenReturn(markedResults);
        Instant before = Instant.now();

        List<Result> results = resultService.getResultsByLeagueAndSeason(301, 2026);

        assertThat(results).isEqualTo(markedResults);
        verifySaved(before,
                stored(301, 5, List.of(round5First, round5Second)),
                stored(301, 6, List.of(round6)),
                stored(301, 7, List.of(round7)));
    }

    @Test
    void getResultsByLeagueAndSeason_shouldNotLookUpOrStoreResultsWithoutCurrentRound() {
        when(roundClientService.getRoundByLeagueAndSeason(302, 2026)).thenReturn(0);
        List<Result> fetchedResults = List.of(result(6, false));
        when(resultClientService.getResultsByLeagueAndSeason(302, 2026)).thenReturn(fetchedResults);
        when(resultClientService.markCurrentRound(fetchedResults, 0)).thenReturn(fetchedResults);

        List<Result> results = resultService.getResultsByLeagueAndSeason(302, 2026);

        assertThat(results).isEqualTo(fetchedResults);
        verify(resultsRepository, never()).findByLeagueIdAndSeason(anyInt(), anyInt());
        verify(resultsRepository, never()).saveAll(any());
    }

    @Test
    void getResultsByLeagueAndSeason_shouldUseCacheForSameLeagueAndSeason() {
        int expectedRound = 5;
        when(roundClientService.getRoundByLeagueAndSeason(113, 2026)).thenReturn(expectedRound);
        List<Result> expectedResults = List.of(new Result(
                1494118,
                "Allsvenskan",
                "Hammarby FF",
                "Mjallby AIF",
                3,
                0,
                LocalDate.of(2026, 4, 4),
                "FT",
                true,
                false,
                expectedRound,
                true
        ));
        when(resultClientService.getResultsByLeagueAndSeason(113, 2026)).thenReturn(expectedResults);

        List<Result> firstCall = resultService.getResultsByLeagueAndSeason(113, 2026);
        List<Result> secondCall = resultService.getResultsByLeagueAndSeason(113, 2026);

        assertThat(secondCall).isEqualTo(firstCall);
        verify(resultClientService, times(1)).getResultsByLeagueAndSeason(113, 2026);
        verify(roundClientService, times(1)).getRoundByLeagueAndSeason(113, 2026);
    }

    @Test
    void getResultsByLeagueAndSeason_shouldUsePersistedCurrentRoundOfToday() {
        CurrentRoundId id = CurrentRoundId.of(LocalDate.now(), 200, 2026);
        when(currentRoundRepository.findById(id)).thenReturn(Optional.of(new CurrentRoundEntity(id, 9)));
        when(resultClientService.getResultsByLeagueAndSeason(200, 2026)).thenReturn(List.of());

        resultService.getResultsByLeagueAndSeason(200, 2026);

        verify(roundClientService, never()).getRoundByLeagueAndSeason(anyInt(), anyInt());
        verify(currentRoundRepository, never()).save(any());
        verify(resultClientService).markCurrentRound(List.of(), 9);
    }

    @Test
    void getResultsByLeagueAndSeason_shouldPersistFetchedCurrentRound() {
        CurrentRoundId id = CurrentRoundId.of(LocalDate.now(), 201, 2026);
        when(currentRoundRepository.findById(id)).thenReturn(Optional.empty());
        when(roundClientService.getRoundByLeagueAndSeason(201, 2026)).thenReturn(4);
        when(resultClientService.getResultsByLeagueAndSeason(201, 2026)).thenReturn(List.of());

        resultService.getResultsByLeagueAndSeason(201, 2026);

        verify(currentRoundRepository).save(new CurrentRoundEntity(id, 4));
    }

    @Test
    void getResultsByLeagueAndSeason_shouldNotPersistMissingCurrentRound() {
        when(currentRoundRepository.findById(any())).thenReturn(Optional.empty());
        when(roundClientService.getRoundByLeagueAndSeason(202, 2026)).thenReturn(0);
        when(resultClientService.getResultsByLeagueAndSeason(202, 2026)).thenReturn(List.of());

        resultService.getResultsByLeagueAndSeason(202, 2026);

        verify(currentRoundRepository, never()).save(any());
    }
}
