package boets.be.nbts.forecasts.domain.calculator;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.results.domain.models.Result;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * This rule awards the basic points of the algorithm for every previous match: a win, a draw or a loss,
 * at home or away.
 */
@Component
@Order(1)
public class BaseMatchResultRule implements PointsCalculationRule {

    @Override
    public CalculationContext calculatePoints(CalculationContext context, ForecastAlgorithm algorithm) {
        int points = 0;
        String team = context.team();
        for (Result result : context.previousResults()) {
            if (isHomeMatch(result, team)) {
                points += calculateHomeMatchPoints(result, algorithm);
            } else if (result.awayTeam().equals(team)) {
                points += calculateAwayMatchPoints(result, algorithm);
            }
        }
        return context.withTeamScore(points);
    }

    static int calculateHomeMatchPoints(Result result, ForecastAlgorithm algorithm) {
        if (result.homeTeamHasWon()) {
            return algorithm.homeMatch().win();
        } else if (result.homeTeamHasLost()) {
            return algorithm.homeMatch().loss();
        } else {
            return algorithm.homeMatch().draw();
        }
    }

    static int calculateAwayMatchPoints(Result result, ForecastAlgorithm algorithm) {
        if (result.homeTeamHasWon()) {
            return algorithm.awayMatch().loss();
        } else if (result.homeTeamHasLost()) {
            return algorithm.awayMatch().win();
        } else {
            return algorithm.awayMatch().draw();
        }
    }
}
