package boets.be.nbts.forecasts.domain.calculator;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.results.domain.models.Result;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * This rule calculates points based on the first two home matches and the first two away matches of the team.
 * If the team wins such a match, it awards the booster points of the algorithm.
 * If the team loses such a match, it deducts them.
 */
@Component
@Order(3)
public class BoosterRule implements PointsCalculationRule {

    @Override
    public CalculationContext calculatePoints(CalculationContext context, ForecastAlgorithm algorithm) {
        int points = 0;
        int homeMatches = 0;
        int awayMatches = 0;
        String team = context.team();
        for (var match: context.previousResults()) {
            if(isHomeMatch(match, team)) {
                homeMatches++;
                points += calculateHomeBoosterPoints(match, homeMatches, algorithm);
            } else {
                awayMatches++;
                points += calculateAwayBoosterPoints(match, awayMatches, algorithm);
            }
        }
        return context.withTeamScore(points);
    }

    static int calculateHomeBoosterPoints(Result result, int index, ForecastAlgorithm algorithm) {
        int points = algorithm.booster().forMatch(index);
        if (result.homeTeamHasWon()) {
            return points;
        } else if (result.homeTeamHasLost()) {
            return -points;
        }
        return 0;
    }

    static int calculateAwayBoosterPoints(Result result, int index, ForecastAlgorithm algorithm) {
        int points = algorithm.booster().forMatch(index);
        if (result.homeTeamHasLost()) {
            return points;
        } else if (result.homeTeamHasWon()) {
            return -points;
        }
        return 0;
    }
}
