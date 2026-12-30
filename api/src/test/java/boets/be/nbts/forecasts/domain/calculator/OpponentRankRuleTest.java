package boets.be.nbts.forecasts.domain.calculator;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithmService;
import boets.be.nbts.forecasts.domain.ForecastCalculator;
import boets.be.nbts.forecasts.domain.ForecastRepository;
import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.forecasts.ingestion.ForecastRawData;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class OpponentRankRuleTest {

    @Test
    void usesTheStandingsOfTheRoundOfTheMatch() {
        assertThat(rankInRound10(stored(9, "B", 4), stored(10, "B", 7), stored(11, "B", 5))).isEqualTo(7);
    }

    @Test
    void usesTheClosestRoundWhenTheRoundIsNotStored() {
        assertThat(rankInRound10(stored(7, "B", 4), stored(12, "B", 7))).isEqualTo(7);
        assertThat(rankInRound10(stored(8, "B", 4), stored(13, "B", 7))).isEqualTo(4);
    }

    @Test
    void usesTheEarlierOfTwoEquallyCloseRounds() {
        assertThat(rankInRound10(stored(11, "B", 7), stored(9, "B", 4))).isEqualTo(4);
    }

    @Test
    void usesTheNextClosestRoundWhenTheOpponentIsNotInTheStandings() {
        assertThat(rankInRound10(stored(10, "Other", 7), stored(12, "B", 4))).isEqualTo(4);
    }

    @Test
    void hasNoRankWhenTheOpponentIsInNoneOfTheStandings() {
        assertThat(rankInRound10()).isZero();
        assertThat(rankInRound10(stored(10, "Other", 7))).isZero();
    }

    @Test
    void scoresAndShowsEveryMatchWithTheRankOfItsOwnRound() {
        CalculationContext context = context(
                List.of(match("A", "B", 10, true, false), match("B", "A", 12, true, false)),
                stored(10, "B", 7), stored(12, "B", 3));

        CalculationContext scored = new HtmlDefinerRule().calculatePoints(new OpponentRankRule().calculatePoints(context, ForecastAlgorithm.initial()), ForecastAlgorithm.initial());

        // home win against the 7th: 18 - 7, away loss against the 3rd: -3
        assertThat(scored.opponentRankScore()).isEqualTo(8);
        assertThat(scored.calculationHtml())
                .contains("Score: 20 + (18 - 7) + 20 (booster) = 51")
                .contains("Score: -5 - 3 - 20 (booster) = -28");
    }

    @Test
    void forecastServicePassesTheStandingsPerRoundToTheCalculation() {
        List<Result> results = new ArrayList<>();
        for (int round = 1; round <= 6; round++) {
            results.add(round % 2 == 0 ? match("B", "A", round, true, false) : match("A", "B", round, true, false));
        }
        results.add(match("A", "B", 7, false, false));
        List<RoundStandings> standingsPerRound = List.of(stored(6, "B", 2));
        ForecastRawData rawData = new ForecastRawData(new ForecastLeague(1, "League", 2026, "BE"), results,
                standingsPerRound, 7);

        assertThat(new ForecastService(mock(ForecastRepository.class), mock(ForecastCalculator.class),
                mock(ResultForecastApi.class), mock(ForecastAlgorithmService.class))
                .prepareDataForForecasting(rawData))
                .hasSize(2)
                .allSatisfy(context -> assertThat(context.standingsPerRound()).isEqualTo(standingsPerRound));
    }

    private static int rankInRound10(RoundStandings... standingsPerRound) {
        Result match = match("A", "B", 10, true, false);
        return OpponentRankRule.getOpponentRankFromMatch(match, context(List.of(match), standingsPerRound));
    }

    private static CalculationContext context(List<Result> matches, RoundStandings... standingsPerRound) {
        return new CalculationContext(18, "A", "Next", 0, 0, null, matches, List.of(standingsPerRound));
    }

    private static RoundStandings stored(int round, String team, int rank) {
        return new RoundStandings(round, List.of(standing(team, rank)));
    }

    private static Standing standing(String team, int rank) {
        return new Standing(1, 2026, rank, team, 0, 0, 0, 0, 0, 0, LocalDate.of(2026, 1, 1));
    }

    private static Result match(String home, String away, int round, boolean homeWon, boolean homeLost) {
        return new Result(round, "League", home, away, 0, 0, LocalDate.of(2026, 1, 1).plusWeeks(round), "FT",
                homeWon, homeLost, round, false);
    }
}
