package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.forecasts.domain.calculator.*;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ForecastCalculatorTest {

    private static final ForecastLeague LEAGUE = new ForecastLeague(1, "League", 2026, "BE");

    @Test
    void calculatesTheCombinedCalculationOfATeam() {
        PointsCalculationEngine engine = new PointsCalculationEngine(List.of(
                new BaseMatchResultRule(), new OpponentRankRule(), new BoosterRule(),
                new NextMatchRule(), new HtmlDefinerRule()));
        Result previous = new Result(1, "League", "A", "B", 2, 0,
                LocalDate.of(2026, 1, 1), "FT", true, false, 1, false);
        Result away = new Result(3, "League", "B", "A", 0, 1,
                LocalDate.of(2025, 12, 1), "FT", false, true, 1, false);
        Result next = new Result(2, "League", "A", "C", null, null,
                LocalDate.of(2026, 1, 8), "NS", false, false, 2, true);
        Standing standing = new Standing(1, 2026, 3, "B", 2, 0, 0, 0, 0, 0, LocalDate.of(2026, 1, 1));

        Forecast forecast = new ForecastCalculator(engine).calculate(LEAGUE, List.of(
                new CalculationContext(18, "A", "C", 0, 0, next, List.of(previous, away),
                        List.of(new RoundStandings(1, List.of(standing))))), ForecastAlgorithm.initial());

        assertThat(forecast.leagueName()).isEqualTo("League");
        assertThat(forecast.countryCode()).isEqualTo("BE");
        assertThat(forecast.round()).isEqualTo(2);
        assertThat(forecast.forecastDetails()).extracting(ForecastDetail::matchId).containsExactly(2);
        assertThat(forecast.forecastDetails()).singleElement().satisfies(detail -> {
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
    void keepsTheRankOfBothTeamsInTheRoundOfTheNextMatch() {
        PointsCalculationEngine engine = mock(PointsCalculationEngine.class);
        when(engine.calculateTotalPoints(any(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        Result next = new Result(2, "League", "A", "B", null, null,
                LocalDate.of(2026, 1, 8), "NS", false, false, 12, true);
        List<RoundStandings> standingsPerRound = List.of(
                new RoundStandings(11, List.of(standing("A", 4), standing("B", 9))),
                new RoundStandings(12, List.of(standing("A", 3), standing("B", 10))));

        var details = new ForecastCalculator(engine).calculate(LEAGUE, List.of(
                new CalculationContext(18, "A", "B", 0, 0, next, List.of(), standingsPerRound),
                new CalculationContext(18, "B", "A", 0, 0, next, List.of(), standingsPerRound)), ForecastAlgorithm.initial()).forecastDetails();

        assertThat(details).extracting(ForecastDetail::teamRank).containsExactly(3, 10);
        assertThat(details).extracting(ForecastDetail::opponentRank).containsExactly(10, 3);
    }

    @Test
    void keepsNoRankOfATeamWithoutStandings() {
        PointsCalculationEngine engine = mock(PointsCalculationEngine.class);
        when(engine.calculateTotalPoints(any(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        Result next = new Result(2, "League", "A", "B", null, null,
                LocalDate.of(2026, 1, 8), "NS", false, false, 12, true);

        var details = new ForecastCalculator(engine).calculate(LEAGUE, List.of(
                new CalculationContext(18, "A", "B", 0, 0, next, List.of(), List.of())), ForecastAlgorithm.initial()).forecastDetails();

        assertThat(details.getFirst().teamRank()).isNull();
        assertThat(details.getFirst().opponentRank()).isNull();
    }

    private static Standing standing(String team, int rank) {
        return new Standing(1, 2026, rank, team, 0, 0, 0, 0, 0, 0, LocalDate.of(2026, 1, 1));
    }

    @Test
    void subtractsEachOpponentsOwnPointsAfterBothScoresAreCalculated() {
        PointsCalculationEngine engine = mock(PointsCalculationEngine.class);
        when(engine.calculateTotalPoints(any(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        Result next = new Result(2, "League", "A", "B", null, null,
                LocalDate.of(2026, 1, 8), "NS", false, false, 2, true);
        CalculationContext a = new CalculationContext(2, "A", "B", 30, 10, next, List.of(), List.of(), "<p>A</p>");
        CalculationContext b = new CalculationContext(2, "B", "A", -5, 5, next, List.of(), List.of(), "<p>B</p>");

        var details = new ForecastCalculator(engine).calculate(LEAGUE, List.of(a, b), ForecastAlgorithm.initial()).forecastDetails();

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
}
