package boets.be.nbts.forecasts.domain.calculator;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.results.domain.models.Result;

public interface PointsCalculationRule {

    CalculationContext calculatePoints(CalculationContext context, ForecastAlgorithm algorithm);

    default boolean isHomeMatch(Result result, String team) {
        return result.homeTeam().equals(team);
    }
}
