package boets.be.nbts.forecasts.ingestion;

import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.leagues.LeagueForecastApi;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MissingForecastServiceTest {

    private static final ForecastLeague LEAGUE = new ForecastLeague(1, "League", 2026, "BE");
    private static final List<RoundStandings> STANDINGS = List.of(new RoundStandings(9, List.of()));

    private final LeagueForecastApi leagues = mock(LeagueForecastApi.class);
    private final ResultForecastApi results = mock(ResultForecastApi.class);
    private final ForecastService forecastService = mock(ForecastService.class);
    private final MissingForecastService service = new MissingForecastService(leagues, results, forecastService);

    @Test
    void calculatesOnlyThePastRoundsWithoutAForecast() {
        List<Result> matches = List.of(match(6, "FT"), match(7, "FT"), match(8, "FT"), match(9, "FT"), match(10, "NS"));
        league(LEAGUE, matches, STANDINGS);
        when(forecastService.isForecastAlreadyCalculated(LEAGUE, 8)).thenReturn(true);
        for (int round : new int[]{7, 9}) {
            ForecastRawData rawData = new ForecastRawData(LEAGUE, matches, STANDINGS, round);
            when(forecastService.canForecastRound(rawData)).thenReturn(true);
            when(forecastService.createForecast(rawData)).thenReturn(round == 7 ? Optional.empty()
                    : Optional.of(new Forecast("League", "BE", round, List.of())));
        }

        assertThat(service.calculateMissingForecasts()).containsExactly(
                new MissingForecasts(1, "League", 2026, List.of(9), List.of(6, 7), null));

        verify(forecastService, never()).createForecast(new ForecastRawData(LEAGUE, matches, STANDINGS, 6));
        verify(forecastService, never()).createForecast(new ForecastRawData(LEAGUE, matches, STANDINGS, 8));
        verify(forecastService, never()).createForecast(new ForecastRawData(LEAGUE, matches, STANDINGS, 10));
        // would store today's standings for a past round
        verify(results, never()).getStandingsForForecasting(anyInt(), anyInt(), anyInt());
    }

    @Test
    void reportsALeagueThatFailsAndHandlesTheOthers() {
        ForecastLeague failing = new ForecastLeague(2, "Failing", 2026, "SE");
        league(LEAGUE, List.of(match(10, "NS")), STANDINGS);
        when(leagues.getSelectedLeaguesForForecasting()).thenReturn(List.of(failing, LEAGUE));
        when(results.getResultsForForecasting(2, 2026)).thenThrow(new IllegalStateException("API failed"));

        assertThat(service.calculateMissingForecasts()).containsExactly(
                new MissingForecasts(2, "Failing", 2026, List.of(), List.of(), "API failed"),
                new MissingForecasts(1, "League", 2026, List.of(), List.of(), null));
    }

    @Test
    void calculatesNothingWithoutStoredStandings() {
        league(LEAGUE, List.of(match(9, "FT"), match(10, "NS")), List.of());

        assertThat(service.calculateMissingForecasts()).singleElement()
                .satisfies(outcome -> assertThat(outcome.error()).contains("No standings stored"));
        verify(forecastService, never()).createForecast(any());
    }

    private void league(ForecastLeague league, List<Result> matches, List<RoundStandings> standings) {
        when(leagues.getSelectedLeaguesForForecasting()).thenReturn(List.of(league));
        when(results.getResultsForForecasting(league.leagueId(), league.season())).thenReturn(matches);
        when(results.getCurrentRound(league.leagueId(), league.season())).thenReturn(Optional.of(match(10, "NS")));
        when(results.findStoredStandingsPerRound(league.leagueId(), league.season())).thenReturn(standings);
    }

    private static Result match(int round, String status) {
        return new Result(round, "League", "A", "B", null, null, LocalDate.of(2026, 1, round), status,
                false, false, round, false);
    }
}
