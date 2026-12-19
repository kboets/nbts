package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.ingestion.ForecastRawData;
import boets.be.nbts.forecasts.domain.calculator.CalculationContext;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.domain.models.Result;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ForecastServiceTest {

    @Mock
    private ForecastRepository forecastRepository;

    @Mock
    private ForecastCalculator forecastCalculator;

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
        Page<Forecast> page = Page.empty(pageRequest);
        when(forecastRepository.findNextRoundForecastDetails(LocalDate.now(), 100, pageRequest)).thenReturn(page);

        assertThat(forecastService.getNextRoundForecasts(100, pageRequest)).isSameAs(page);
    }

    @Test
    void hasEnoughResultsForForecasting_shouldReturnFalseWhenCurrentRoundIsBelowSeven() {
        boolean hasEnoughResults = hasEnoughResultsForForecasting(List.of(
                result(5, false),
                result(6, true)
        ));

        assertThat(hasEnoughResults).isFalse();
    }

    @Test
    void hasEnoughResultsForForecasting_shouldReturnTrueWhenCurrentRoundIsSeven() {
        boolean hasEnoughResults = hasEnoughResultsForForecasting(List.of(
                result(6, false),
                result(7, true)
        ));

        assertThat(hasEnoughResults).isTrue();
    }

    private boolean hasEnoughResultsForForecasting(List<Result> results) {
        return ReflectionTestUtils.invokeMethod(
                forecastService,
                "hasEnoughResultsForForecasting",
                results
        );
    }

    private Result result(int round, boolean isCurrent) {
        return createResult(round, "Home " + round, "Away " + round, round, LocalDate.of(2026, 1, round), isCurrent);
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
        when(forecastRepository.existsById(new ForecastRound(7, 1, 2026))).thenReturn(true);

        assertThat(forecastService.isForecastAlreadyCalculated(rawData)).isTrue();
        verify(forecastRepository, never()).findAll();
    }

    @Test
    void isForecastAlreadyCalculated_shouldReturnFalseWhenNoForecastIsStoredForTheCurrentRound() {
        ForecastLeague league = new ForecastLeague(1, "Allsvenskan", 2026, "SE");
        ForecastRawData rawData = new ForecastRawData(league, Collections.emptyList(), Collections.emptyList(), 8);
        when(forecastRepository.existsById(new ForecastRound(8, 1, 2026))).thenReturn(false);

        assertThat(forecastService.isForecastAlreadyCalculated(rawData)).isFalse();
    }

    @Test
    void currentRoundAlreadyStarted_shouldReturnFalseWhenNoMatchOfTheCurrentRoundHasStarted() {
        ForecastRawData rawData = rawData(8,
                matchWithStatus(1, 7, "FT"),
                matchWithStatus(2, 8, "NS"),
                matchWithStatus(3, 8, "TBD"),
                matchWithStatus(4, 8, "PST"),
                matchWithStatus(5, 8, "CANC"));

        assertThat(forecastService.currentRoundAlreadyStarted(rawData)).isFalse();
    }

    @Test
    void currentRoundAlreadyStarted_shouldReturnTrueWhenAMatchOfTheCurrentRoundIsPlaying() {
        ForecastRawData rawData = rawData(8, matchWithStatus(1, 8, "NS"), matchWithStatus(2, 8, "1H"));

        assertThat(forecastService.currentRoundAlreadyStarted(rawData)).isTrue();
    }

    @Test
    void currentRoundAlreadyStarted_shouldReturnTrueWhenAMatchOfTheCurrentRoundIsFinished() {
        ForecastRawData rawData = rawData(8, matchWithStatus(1, 8, "FT"), matchWithStatus(2, 8, "NS"));

        assertThat(forecastService.currentRoundAlreadyStarted(rawData)).isTrue();
    }

    @Test
    void canForecastResults_shouldReturnFalseWhenThereAreNoResults() {
        assertThat(forecastService.canForecastResults(List.of())).isFalse();
    }

    @Test
    void prepareDataForForecasting_shouldSkipTeamsWithoutAMatchInTheCurrentRound() {
        ForecastRawData rawData = leagueInRoundSeven("NS");

        List<CalculationContext> contexts = forecastService.prepareDataForForecasting(rawData);

        assertThat(contexts).extracting(CalculationContext::team).containsExactlyInAnyOrder("A", "B");
        assertThat(contexts).allSatisfy(context -> assertThat(context.nextMatch().resultId()).isEqualTo(NEXT_MATCH_ID));
    }

    @Test
    void forecastCurrentRound_shouldCalculateAndStoreTheForecastOfTheCurrentRound() {
        ForecastRawData rawData = leagueInRoundSeven("NS");
        Forecast forecast = new Forecast("Allsvenskan", "SE", 7, List.of());
        when(forecastRepository.existsById(new ForecastRound(7, 1, 2026))).thenReturn(false);
        when(forecastCalculator.calculate(eq(rawData.league()), anyList())).thenReturn(forecast);

        forecastService.forecastCurrentRound(rawData);

        verify(forecastRepository).save(new ForecastEntity(new ForecastRound(7, 1, 2026), List.of(forecast)));
    }

    @Test
    void forecastCurrentRound_shouldSkipARoundThatIsAlreadyForecasted() {
        ForecastRawData rawData = leagueInRoundSeven("NS");
        when(forecastRepository.existsById(new ForecastRound(7, 1, 2026))).thenReturn(true);

        forecastService.forecastCurrentRound(rawData);

        verify(forecastCalculator, never()).calculate(any(), any());
        verify(forecastRepository, never()).save(any());
    }

    @Test
    void forecastCurrentRound_shouldSkipARoundThatHasAlreadyStarted() {
        ForecastRawData rawData = leagueInRoundSeven("1H");

        forecastService.forecastCurrentRound(rawData);

        verify(forecastCalculator, never()).calculate(any(), any());
        verify(forecastRepository, never()).save(any());
    }

    @Test
    void forecastCurrentRound_shouldSkipALeagueWithoutEnoughResults() {
        ForecastRawData rawData = rawData(7, matchWithStatus(1, 7, "NS"));

        forecastService.forecastCurrentRound(rawData);

        verify(forecastCalculator, never()).calculate(any(), any());
        verify(forecastRepository, never()).save(any());
    }

    @Test
    void createForecast_shouldStoreNothingWhenNoTeamCanBeForecasted() {
        ForecastRawData rawData = rawData(7, matchWithStatus(1, 7, "NS"));

        assertThat(forecastService.createForecast(rawData)).isEmpty();

        verify(forecastCalculator, never()).calculate(any(), any());
        verify(forecastRepository, never()).save(any());
    }

    @Test
    void getForecasts_shouldReturnTheStoredForecastsOrNothing() {
        Forecast forecast = new Forecast("Allsvenskan", "SE", 7, List.of());
        when(forecastRepository.findById(new ForecastRound(7, 1, 2026)))
                .thenReturn(Optional.of(new ForecastEntity(new ForecastRound(7, 1, 2026), List.of(forecast))));
        when(forecastRepository.findById(new ForecastRound(8, 1, 2026))).thenReturn(Optional.empty());

        assertThat(forecastService.getForecasts(1, 7, 2026)).containsExactly(forecast);
        assertThat(forecastService.getForecasts(1, 8, 2026)).isEmpty();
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
