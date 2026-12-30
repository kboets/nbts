package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.forecasts.domain.calculator.CalculationContext;
import boets.be.nbts.forecasts.domain.calculator.PointsCalculationEngine;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Calculates the forecast of a round: the points of every team, minus the points of its opponent in the same match.
 */
@Component
@RequiredArgsConstructor
public class ForecastCalculator {

    private final PointsCalculationEngine pointsCalculationEngine;

    /**
     * @param league   - the league of the round
     * @param contexts - the prepared data of every team to forecast, each with a next match in the same round;
     *                 must not be empty
     * @param algorithm - the algorithm that determines the points
     * @return the forecast of the round, with one detail per team
     */
    public Forecast calculate(ForecastLeague league, List<CalculationContext> contexts, ForecastAlgorithm algorithm) {
        // calculate all forecast details before matching opponents
        List<ForecastForMatch> detailsByMatch = new ArrayList<>();
        for (var context : contexts) {
            CalculationContext resultContext = pointsCalculationEngine.calculateTotalPoints(context, algorithm);
            int totalOwnPoints = resultContext.teamScore() + resultContext.opponentRankScore();
            ForecastDetail detail = new ForecastDetail(resultContext.nextMatch().matchDate(), resultContext.nextMatch().homeTeam(),
                    resultContext.team(), resultContext.opponent(), resultContext.teamScore(), resultContext.opponentRankScore(),
                    totalOwnPoints, null, totalOwnPoints, resultContext.calculationHtml(),
                    resultContext.nextMatch().resultId(), rankInNextRound(resultContext, resultContext.team()),
                    rankInNextRound(resultContext, resultContext.opponent()));
            detailsByMatch.add(new ForecastForMatch(resultContext.nextMatch().resultId(), detail));
        }

        List<ForecastDetail> forecastDetails = new ArrayList<>();
        for (var forecastForMatch : detailsByMatch) {
            forecastDetails.add(withOpponentPoints(forecastForMatch, detailsByMatch));
        }
        return new Forecast(league.name(), league.countryCode(), contexts.getFirst().nextMatch().round(), forecastDetails);
    }

    private static Integer rankInNextRound(CalculationContext context, String team) {
        return context.rankOf(team, context.nextMatch().round()).orElse(null);
    }

    private static ForecastDetail withOpponentPoints(ForecastForMatch forecastForMatch, List<ForecastForMatch> detailsByMatch) {
        ForecastDetail ownDetail = forecastForMatch.detail();
        Integer opponentPoints = detailsByMatch.stream()
                .filter(candidate -> candidate.matchId() == forecastForMatch.matchId())
                .map(ForecastForMatch::detail)
                .filter(candidate -> candidate.team().equals(ownDetail.opponent())
                        && ownDetail.team().equals(candidate.opponent()))
                .map(ForecastDetail::totalOwnPoints)
                .findFirst().orElse(null);
        if (opponentPoints == null) {
            return ownDetail;
        }
        ForecastDetail detail = ownDetail.withTotalOpponentPoints(opponentPoints);
        String calculationHtml = detail.calculationHtml()
                + "<h3>Eind score inclusief tegenstander</h3><p>"
                + detail.totalOwnPoints() + " - (" + opponentPoints + ") = <b>"
                + detail.totalPoints() + "</b></p>";
        return detail.withCalculationHtml(calculationHtml);
    }

    private record ForecastForMatch(int matchId, ForecastDetail detail) {}
}
