package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithmService;
import boets.be.nbts.forecasts.ingestion.ForecastRawData;
import boets.be.nbts.forecasts.domain.calculator.CalculationContext;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ForecastServiceTest {

    @Mock
    private ForecastRepository forecastRepository;

    @Mock
    private ForecastCalculator forecastCalculator;

    @Mock
    private ResultForecastApi resultForecastApi;

    @Mock
    private ForecastAlgorithmService forecastAlgorithmService;

    @InjectMocks
    private ForecastService forecastService;

    private Logger logger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        logger = (Logger) LoggerFactory.getLogger(ForecastService.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        logger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logAppender);
        logAppender.stop();
    }

    @Test
    void getNextRoundForecasts_shouldOnlyAskForMatchesFromTodayWithTheMinimumPoints() {
        PageRequest pageRequest = PageRequest.of(0, 20);
        Page<RoundForecastDetail> page = new PageImpl<>(List.of(
                new RoundForecastDetail(new ForecastRound("initial", 7, 1, 2026), "Allsvenskan", "SE", forecastDetail("A", "B", 2, 15))),
                pageRequest, 1);
        when(forecastRepository.findNextRoundForecastDetails("initial", LocalDate.now(), 100, pageRequest)).thenReturn(page);

        assertThat(forecastService.getNextRoundForecasts("initial", 100, pageRequest)).isEqualTo(new PageImpl<>(List.of(
                new Forecast("Allsvenskan", "SE", 7, List.of(forecastDetail("A", "B", 2, 15)))), pageRequest, 1));
        // both ranks are stored: no need to look them up
        verifyNoInteractions(resultForecastApi);
    }

    @Test
    void pagedForecasts_shouldLookUpMissingRanksInTheStandingsOfTheirLeagueAndSeason() {
        PageRequest pageRequest = PageRequest.of(0, 20);
        Page<RoundForecastDetail> page = new PageImpl<>(List.of(
                new RoundForecastDetail(new ForecastRound("initial", 7, 1, 2026), "Allsvenskan", "SE", forecastDetail("A", "B", null, null)),
                new RoundForecastDetail(new ForecastRound("initial", 8, 1, 2026), "Allsvenskan", "SE", forecastDetail("B", "A", null, null)),
                new RoundForecastDetail(new ForecastRound("initial", 7, 2, 2025), "Other", "NL", forecastDetail("A", "B", null, null))),
                pageRequest, 3);
        when(forecastRepository.findForecastDetailsAbovePoints("initial", 100, pageRequest)).thenReturn(page);
        when(forecastRepository.findHighestForecastDetailPerRound("initial", pageRequest)).thenReturn(page);
        when(forecastRepository.findNextRoundForecastDetails("initial", LocalDate.now(), null, pageRequest)).thenReturn(page);
        when(resultForecastApi.findStoredStandingsPerRound(1, 2026)).thenReturn(List.of(
                standings(7, "A", "B"), standings(8, "B", "A")));
        when(resultForecastApi.findStoredStandingsPerRound(2, 2025)).thenReturn(List.of(standings(6, "X", "Y", "B")));

        for (Page<Forecast> forecasts : List.of(forecastService.getTopForecasts("initial", pageRequest),
                forecastService.getHighestForecastPerRound("initial", pageRequest),
                forecastService.getNextRoundForecasts("initial", null, pageRequest))) {
            assertThat(forecasts.getTotalElements()).isEqualTo(3);
            assertThat(forecasts.getContent()).containsExactly(
                    new Forecast("Allsvenskan", "SE", 7, List.of(forecastDetail("A", "B", 1, 2))),
                    new Forecast("Allsvenskan", "SE", 8, List.of(forecastDetail("B", "A", 1, 2))),
                    // closest stored round; a team that is in none of the standings has no rank
                    new Forecast("Other", "NL", 7, List.of(forecastDetail("A", "B", null, 3))));
        }
        // once per request for a league and season, not once per forecast
        verify(resultForecastApi, times(3)).findStoredStandingsPerRound(1, 2026);
    }

    @Test
    void getForecasts_shouldLookUpOnlyMissingRanks() {
        ForecastRound round = new ForecastRound("initial", 7, 1, 2026);
        when(forecastRepository.findById(round)).thenReturn(Optional.of(new ForecastEntity(round, List.of(
                new Forecast("Allsvenskan", "SE", 7, List.of(
                        forecastDetail("A", "B", null, null), forecastDetail("B", "A", 9, null)))))));
        when(resultForecastApi.findStoredStandingsPerRound(1, 2026)).thenReturn(List.of(standings(7, "A", "B")));

        assertThat(forecastService.getForecasts("initial", 1, 7, 2026)).containsExactly(new Forecast("Allsvenskan", "SE", 7,
                List.of(forecastDetail("A", "B", 1, 2), forecastDetail("B", "A", 9, 1))));
        // looking up does not change what is stored
        verify(forecastRepository, never()).save(any());
    }

    private static ForecastDetail forecastDetail(String team, String opponent, Integer teamRank, Integer opponentRank) {
        return new ForecastDetail(LocalDate.of(2026, 1, 7), team, team, opponent, 0, 0, 170, 10, 160, "<p></p>", 501,
                teamRank, opponentRank);
    }

    /** Standings with the teams in the given order: the first one is ranked 1st. */
    private static RoundStandings standings(int round, String... teams) {
        List<Standing> standings = new ArrayList<>();
        for (String team : teams) {
            standings.add(new Standing(1, 2026, standings.size() + 1, team, 0, 0, 0, 0, 0, 0, LocalDate.of(2026, 1, 1)));
        }
        return new RoundStandings(round, standings);
    }

    private Result createResult(int id, String homeTeam, String awayTeam, int round, LocalDate matchDate, boolean isCurrent) {
        return new Result(
                id,
                "Allsvenskan",
                homeTeam,
                awayTeam,
                1,
                0,
                matchDate,
                "FT",
                true,
                false,
                round,
                isCurrent
        );
    }

    @Test
    void isForecastAlreadyCalculated_shouldLookUpTheForecastOfTheCurrentRound() {
        ForecastLeague league = new ForecastLeague(1, "Allsvenskan", 2026, "SE");
        ForecastRawData rawData = new ForecastRawData(league, Collections.emptyList(), Collections.emptyList(), 7);
        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(ForecastAlgorithm.initial()));
        when(forecastRepository.existsById(new ForecastRound("initial", 7, 1, 2026))).thenReturn(true);

        assertThat(forecastService.isForecastAlreadyCalculated(rawData)).isTrue();
        verify(forecastRepository, never()).findAll();
    }

    @Test
    void isForecastAlreadyCalculated_shouldReturnFalseWhenNoForecastIsStoredForTheCurrentRound() {
        ForecastLeague league = new ForecastLeague(1, "Allsvenskan", 2026, "SE");
        ForecastRawData rawData = new ForecastRawData(league, Collections.emptyList(), Collections.emptyList(), 8);
        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(ForecastAlgorithm.initial()));
        when(forecastRepository.existsById(new ForecastRound("initial", 8, 1, 2026))).thenReturn(false);

        assertThat(forecastService.isForecastAlreadyCalculated(rawData)).isFalse();
    }

    @Test
    void roundAlreadyStarted_shouldReturnFalseWhenNoMatchOfTheCurrentRoundHasStarted() {
        ForecastRawData rawData = rawData(8,
                matchWithStatus(1, 7, "FT"),
                matchWithStatus(2, 8, "NS"),
                matchWithStatus(3, 8, "TBD"),
                matchWithStatus(4, 8, "PST"),
                matchWithStatus(5, 8, "CANC"));

        assertThat(forecastService.roundAlreadyStarted(rawData)).isFalse();
    }

    @Test
    void roundAlreadyStarted_shouldReturnTrueWhenAMatchOfTheCurrentRoundIsPlaying() {
        ForecastRawData rawData = rawData(8, matchWithStatus(1, 8, "NS"), matchWithStatus(2, 8, "1H"));

        assertThat(forecastService.roundAlreadyStarted(rawData)).isTrue();
    }

    @Test
    void roundAlreadyStarted_shouldReturnTrueWhenAMatchOfTheCurrentRoundIsFinished() {
        ForecastRawData rawData = rawData(8, matchWithStatus(1, 8, "FT"), matchWithStatus(2, 8, "NS"));

        assertThat(forecastService.roundAlreadyStarted(rawData)).isTrue();
    }

    @Test
    void canForecastRound_shouldReturnFalseWhenThereAreNoResults() {
        assertThat(forecastService.canForecastRound(rawData(8))).isFalse();
    }

    @Test
    void canForecastRound_shouldReturnFalseBeforeRoundSeven() {
        assertThat(forecastService.canForecastRound(rawData(6, matchWithStatus(1, 6, "NS")))).isFalse();
    }

    @Test
    void canForecastRound_shouldReturnTrueFromRoundSeven() {
        assertThat(forecastService.canForecastRound(rawData(7, matchWithStatus(1, 7, "NS")))).isTrue();
    }

    @Test
    void prepareDataForForecasting_shouldSkipTeamsWithoutAMatchInTheCurrentRound() {
        ForecastRawData rawData = leagueInRoundSeven("NS");

        List<CalculationContext> contexts = forecastService.prepareDataForForecasting(rawData);

        assertThat(contexts).extracting(CalculationContext::team).containsExactlyInAnyOrder("A", "B");
        assertThat(contexts).allSatisfy(context -> assertThat(context.nextMatch().resultId()).isEqualTo(NEXT_MATCH_ID));
    }

    @Test
    void prepareDataForForecasting_shouldOnlyUseResultsFromBeforeAMatchThatHasBeenPlayed() {
        List<Result> results = new ArrayList<>(leagueInRoundSeven("FT").results());
        // A - C of round 3 was postponed until after round 7; A also played at home in round 0
        results.removeIf(result -> result.resultId() == 5);
        results.add(createResult(5, "A", "C", 3, LocalDate.of(2026, 1, 9), false));
        results.add(createResult(50, "A", "D", 0, LocalDate.of(2025, 12, 31), false));

        CalculationContext context = forecastService.prepareDataForForecasting(
                        new ForecastRawData(new ForecastLeague(1, "Allsvenskan", 2026, "SE"), results, List.of(), 7))
                .stream().filter(candidate -> candidate.team().equals("A")).findFirst().orElseThrow();

        // neither the match of round 7 itself (100) nor the postponed match (5)
        assertThat(context.previousResults()).extracting(Result::resultId).containsExactly(10, 1, 50, 11, 7, 4);
        assertThat(context.nextMatch().resultId()).isEqualTo(NEXT_MATCH_ID);
    }

    @Test
    void forecastRound_shouldCalculateAndStoreTheForecastOfTheCurrentRound() {
        ForecastRawData rawData = leagueInRoundSeven("NS");
        Forecast forecast = new Forecast("Allsvenskan", "SE", 7, List.of());
        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(ForecastAlgorithm.initial()));
        when(forecastRepository.existsById(new ForecastRound("initial", 7, 1, 2026))).thenReturn(false);
        when(forecastCalculator.calculate(eq(rawData.league()), anyList(), eq(ForecastAlgorithm.initial()))).thenReturn(forecast);

        forecastService.forecastRound(rawData);

        verify(forecastRepository).save(new ForecastEntity(new ForecastRound("initial", 7, 1, 2026), List.of(forecast)));
    }

    @Test
    void forecastRound_shouldCalculateAndStoreAForecastForEveryAlgorithm() {
        ForecastRawData rawData = leagueInRoundSeven("NS");
        ForecastAlgorithm other = otherAlgorithm();
        Forecast forecast = new Forecast("Allsvenskan", "SE", 7, List.of());
        Forecast otherForecast = new Forecast("Allsvenskan", "SE", 7, List.of(forecastDetail("A", "B", 1, 2)));
        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(ForecastAlgorithm.initial(), other));
        when(forecastCalculator.calculate(eq(rawData.league()), anyList(), eq(ForecastAlgorithm.initial()))).thenReturn(forecast);
        when(forecastCalculator.calculate(eq(rawData.league()), anyList(), eq(other))).thenReturn(otherForecast);

        forecastService.forecastRound(rawData);

        verify(forecastRepository).save(new ForecastEntity(new ForecastRound("initial", 7, 1, 2026), List.of(forecast)));
        verify(forecastRepository).save(new ForecastEntity(new ForecastRound("other", 7, 1, 2026), List.of(otherForecast)));
    }

    @Test
    void forecastRound_shouldOnlyCalculateTheAlgorithmsWithoutAForecast() {
        ForecastRawData rawData = leagueInRoundSeven("NS");
        ForecastAlgorithm other = otherAlgorithm();
        Forecast forecast = new Forecast("Allsvenskan", "SE", 7, List.of());
        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(ForecastAlgorithm.initial(), other));
        when(forecastRepository.existsById(any())).thenAnswer(invocation ->
                invocation.<ForecastRound>getArgument(0).algorithm().equals("initial"));
        when(forecastCalculator.calculate(eq(rawData.league()), anyList(), eq(other))).thenReturn(forecast);

        assertThat(forecastService.isForecastAlreadyCalculated(rawData)).isFalse();
        forecastService.forecastRound(rawData);

        verify(forecastCalculator, never()).calculate(any(), any(), eq(ForecastAlgorithm.initial()));
        verify(forecastRepository, times(1)).save(any());
        verify(forecastRepository).save(new ForecastEntity(new ForecastRound("other", 7, 1, 2026), List.of(forecast)));
    }

    private static ForecastAlgorithm otherAlgorithm() {
        ForecastAlgorithm initial = ForecastAlgorithm.initial();
        return new ForecastAlgorithm("other", initial.homeMatch(), initial.awayMatch(), initial.nextMatch(),
                new ForecastAlgorithm.BoosterPoints(5, 2));
    }

    @Test
    void forecastRound_shouldSkipARoundThatIsAlreadyForecasted() {
        ForecastRawData rawData = leagueInRoundSeven("NS");
        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(ForecastAlgorithm.initial()));
        when(forecastRepository.existsById(new ForecastRound("initial", 7, 1, 2026))).thenReturn(true);

        forecastService.forecastRound(rawData);

        verify(forecastCalculator, never()).calculate(any(), any(), any());
        verify(forecastRepository, never()).save(any());
    }

    @Test
    void forecastRound_shouldSkipARoundThatHasAlreadyStarted() {
        ForecastRawData rawData = leagueInRoundSeven("1H");
        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(ForecastAlgorithm.initial()));

        forecastService.forecastRound(rawData);

        verify(forecastCalculator, never()).calculate(any(), any(), any());
        verify(forecastRepository, never()).save(any());
    }

    @Test
    void forecastRound_shouldSkipARoundBeforeRoundSeven() {
        ForecastRawData rawData = rawData(6, matchWithStatus(1, 6, "NS"));
        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(ForecastAlgorithm.initial()));

        forecastService.forecastRound(rawData);

        verify(forecastCalculator, never()).calculate(any(), any(), any());
        verify(forecastRepository, never()).save(any());
    }

    @Test
    void createForecast_shouldStoreNothingWhenNoTeamCanBeForecasted() {
        ForecastRawData rawData = rawData(7, matchWithStatus(1, 7, "NS"));

        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(ForecastAlgorithm.initial()));

        assertThat(forecastService.createForecasts(rawData)).isEmpty();

        verify(forecastCalculator, never()).calculate(any(), any(), any());
        verify(forecastRepository, never()).save(any());
    }

    @Test
    void getForecasts_shouldReturnTheStoredForecastsOrNothing() {
        Forecast forecast = new Forecast("Allsvenskan", "SE", 7, List.of());
        when(forecastRepository.findById(new ForecastRound("initial", 7, 1, 2026)))
                .thenReturn(Optional.of(new ForecastEntity(new ForecastRound("initial", 7, 1, 2026), List.of(forecast))));
        when(forecastRepository.findById(new ForecastRound("initial", 8, 1, 2026))).thenReturn(Optional.empty());

        assertThat(forecastService.getForecasts("initial", 1, 7, 2026)).containsExactly(forecast);
        assertThat(forecastService.getForecasts("initial", 1, 8, 2026)).isEmpty();
    }

    private static final int NEXT_MATCH_ID = 100;

    /**
     * Teams A, B, C and D each played 3 home and 3 away matches in rounds 1 to 6.
     * In the current round 7 only A - B is scheduled (with the given status), so C and D have no next match;
     * round 8 is still to come.
     */
    private ForecastRawData leagueInRoundSeven(String nextMatchStatus) {
        List<Result> results = new ArrayList<>();
        String[][] fixtures = {
                {"A", "B"}, {"C", "D"}, {"B", "C"}, {"D", "A"}, {"A", "C"}, {"B", "D"},
                {"B", "A"}, {"D", "C"}, {"C", "B"}, {"A", "D"}, {"C", "A"}, {"D", "B"}};
        for (int i = 0; i < fixtures.length; i++) {
            int round = i / 2 + 1;
            results.add(createResult(i + 1, fixtures[i][0], fixtures[i][1], round, LocalDate.of(2026, 1, round), false));
        }
        results.add(new Result(NEXT_MATCH_ID, "Allsvenskan", "A", "B", null, null,
                LocalDate.of(2026, 1, 7), nextMatchStatus, false, false, 7, true));
        results.add(new Result(101, "Allsvenskan", "C", "D", null, null,
                LocalDate.of(2026, 1, 8), "NS", false, false, 8, false));
        return new ForecastRawData(new ForecastLeague(1, "Allsvenskan", 2026, "SE"), results, List.of(), 7);
    }

    private ForecastRawData rawData(int currentRound, Result... results) {
        return new ForecastRawData(new ForecastLeague(1, "Allsvenskan", 2026, "SE"), List.of(results), List.of(), currentRound);
    }

    private Result matchWithStatus(int id, int round, String status) {
        return new Result(id, "Allsvenskan", "Home " + id, "Away " + id, null, null,
                LocalDate.of(2026, 1, round), status, false, false, round, false);
    }
}
