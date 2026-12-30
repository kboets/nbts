package boets.be.nbts.forecasts.domain.calculator;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.results.domain.models.Result;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * This rule calculates points based on the next match of the team.
 * The algorithm determines the points for a home match and for an away match.
 */
@Component
@Order(4)
public class NextMatchRule implements PointsCalculationRule {

    @Override
    public CalculationContext calculatePoints(CalculationContext context, ForecastAlgorithm algorithm) {
        return context.withTeamScore(calculateNextMatchPoints(context.nextMatch(), context.team(), algorithm));
    }

    static int calculateNextMatchPoints(Result nextMatch, String team, ForecastAlgorithm algorithm) {
        if (nextMatch.homeTeam().equals(team)) {
            return algorithm.nextMatch().home();
        } else if (nextMatch.awayTeam().equals(team)) {
            return algorithm.nextMatch().away();
        }
        return 0;
    }
}
