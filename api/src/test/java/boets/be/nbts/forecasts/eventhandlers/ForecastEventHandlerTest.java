package boets.be.nbts.forecasts.eventhandlers;

import boets.be.nbts.forecasts.ingestion.ForecastCollectedEvent;
import boets.be.nbts.forecasts.ingestion.ForecastRawData;
import boets.be.nbts.forecasts.domain.ForecastEntity;
import boets.be.nbts.forecasts.domain.ForecastRepository;
import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.forecasts.domain.calculator.*;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.Standing;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ForecastEventHandlerTest {

    @Test
    void storesCombinedCalculationWithForecast() {
        ForecastService service = mock(ForecastService.class);
        PointsCalculationEngine engine = new PointsCalculationEngine(List.of(
                new BaseMatchResultRule(), new OpponentRankRule(), new BoosterRule(),
                new NextMatchRule(), new HtmlDefinerRule()));
        ForecastRepository repository = mock(ForecastRepository.class);
        ForecastService cache = new ForecastService(repository);
        doAnswer(invocation -> {
            cache.saveForecast(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(service).saveForecast(any(), any());
        Result previous = new Result(1, "League", "A", "B", 2, 0,
                LocalDate.of(2026, 1, 1), "FT", true, false, 1, false);
        Result away = new Result(3, "League", "B", "A", 0, 1,
                LocalDate.of(2025, 12, 1), "FT", false, true, 1, false);
        Result next = new Result(2, "League", "A", "C", null, null,
                LocalDate.of(2026, 1, 8), "NS", false, false, 2, true);
        Standing standing = new Standing(1, 2026, 3, "B", 2, 0, 0, 0, 0, 0, LocalDate.of(2026, 1, 1));
        ForecastRawData raw = new ForecastRawData(new ForecastLeague(1, "League", 2026, "BE"),
                List.of(previous, next), List.of(standing), 1);
        when(service.canForecastResults(raw.results())).thenReturn(true);
        when(service.prepareDataForForecasting(raw)).thenReturn(List.of(
                new CalculationContext(18, "A", "C", 0, 0, next, List.of(previous, away), List.of(standing))));

        new ForecastEventHandler(service, engine).onForecastDataCollected(new ForecastCollectedEvent(List.of(raw)));

        ArgumentCaptor<ForecastEntity> saved = ArgumentCaptor.forClass(ForecastEntity.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().id()).isEqualTo(new ForecastRound(2, 1, 2026));
        List<Forecast> forecasts = cache.getForecasts(1, 2, 2026);
        assertThat(saved.getValue().forecasts()).isEqualTo(forecasts);
        assertThat(forecasts).hasSize(1);
        assertThat(forecasts.getFirst().forecastDetails()).singleElement().satisfies(detail -> {
            assertThat(detail.totalOwnPoints()).isEqualTo(130);
            assertThat(detail.totalOpponentPoints()).isNull();
            assertThat(detail.totalPoints()).isEqualTo(130);
            assertThat(detail.calculationHtml())
                    .containsSubsequence("Berekening thuiswedstrijden", "Eind score thuis wedstrijd : 55",
                            "Berekening uitwedstrijden", "Eind score uit wedstrijd : 65",
                            "Volgende wedstrijd is thuis", ">Eind score</span>")
                    .contains("Score: 20 + (18 - 3) + 20 (booster) = 55",
                            "Score: 30 + (18 - 3) + 20 (booster) = 65",
                            "<p>Volgende wedstrijd is thuis</p><p><b>A</b> - C: voeg extra punten toe: 10</p>")
                    .endsWith("<p>55 + 65 + 10 = <b>130</b></p>");
        });
    }

    @Test
    void subtractsEachOpponentsOwnPointsAfterBothScoresAreCalculated() {
        ForecastService service = mock(ForecastService.class);
        PointsCalculationEngine engine = mock(PointsCalculationEngine.class);
        Result next = new Result(2, "League", "A", "B", null, null,
                LocalDate.of(2026, 1, 8), "NS", false, false, 2, true);
        ForecastRawData raw = new ForecastRawData(new ForecastLeague(1, "League", 2026, "BE"),
                List.of(next), List.of(), 1);
        CalculationContext a = new CalculationContext(2, "A", "B", 30, 10, next, List.of(), List.of(), "<p>A</p>");
        CalculationContext b = new CalculationContext(2, "B", "A", -5, 5, next, List.of(), List.of(), "<p>B</p>");
        when(service.canForecastResults(raw.results())).thenReturn(true);
        when(service.prepareDataForForecasting(raw)).thenReturn(List.of(a, b));
        when(engine.calculateTotalPoints(any())).thenAnswer(invocation -> invocation.getArgument(0));

        new ForecastEventHandler(service, engine).onForecastDataCollected(new ForecastCollectedEvent(List.of(raw)));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Forecast>> saved = ArgumentCaptor.forClass(List.class);
        verify(service).saveForecast(any(), saved.capture());
        var details = saved.getValue().getFirst().forecastDetails();
        assertThat(details).hasSize(2);
        assertThat(details.getFirst().totalOwnPoints()).isEqualTo(40);
        assertThat(details.getFirst().totalOpponentPoints()).isZero();
        assertThat(details.getFirst().totalPoints()).isEqualTo(40);
        assertThat(details.getFirst().calculationHtml()).endsWith("<p>40 - (0) = <b>40</b></p>");
        assertThat(details.get(1).totalOwnPoints()).isZero();
        assertThat(details.get(1).totalOpponentPoints()).isEqualTo(40);
        assertThat(details.get(1).totalPoints()).isEqualTo(-40);
        assertThat(details.get(1).calculationHtml()).endsWith("<p>0 - (40) = <b>-40</b></p>");
    }

    @Test
    void skipsLeagueWhenTheCurrentRoundHasAlreadyStarted() {
        ForecastService service = mock(ForecastService.class);
        PointsCalculationEngine engine = mock(PointsCalculationEngine.class);
        ForecastRawData raw = new ForecastRawData(new ForecastLeague(1, "League", 2026, "BE"), List.of(), List.of(), 8);
        when(service.currentRoundAlreadyStarted(raw)).thenReturn(true);

        new ForecastEventHandler(service, engine).onForecastDataCollected(new ForecastCollectedEvent(List.of(raw)));

        verify(service, never()).prepareDataForForecasting(any());
        verify(service, never()).saveForecast(any(), any());
    }

    @Test
    void skipsLeagueWithoutCalculationContextsAndForecastsTheOthers() {
        ForecastService service = mock(ForecastService.class);
        PointsCalculationEngine engine = mock(PointsCalculationEngine.class);
        Result next = new Result(2, "Other", "A", "B", null, null,
                LocalDate.of(2026, 1, 8), "NS", false, false, 8, true);
        ForecastRawData empty = new ForecastRawData(new ForecastLeague(1, "League", 2026, "BE"), List.of(), List.of(), 8);
        ForecastRawData other = new ForecastRawData(new ForecastLeague(2, "Other", 2026, "NL"), List.of(next), List.of(), 8);
        when(service.canForecastResults(any())).thenReturn(true);
        when(service.prepareDataForForecasting(empty)).thenReturn(List.of());
        when(service.prepareDataForForecasting(other)).thenReturn(List.of(
                new CalculationContext(2, "A", "B", 10, 0, next, List.of(), List.of(), "")));
        when(engine.calculateTotalPoints(any())).thenAnswer(invocation -> invocation.getArgument(0));

        new ForecastEventHandler(service, engine).onForecastDataCollected(new ForecastCollectedEvent(List.of(empty, other)));

        verify(service).saveForecast(eq(new ForecastRound(8, 2, 2026)), any());
        verify(service, never()).saveForecast(eq(new ForecastRound(8, 1, 2026)), any());
    }
}
