package boets.be.nbts.forecasts.domain.calculator;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PointsCalculationEngine {

    private final List<PointsCalculationRule> rules;

    public PointsCalculationEngine(List<PointsCalculationRule> rules) {
        this.rules = rules;
    }

    public CalculationContext calculateTotalPoints(CalculationContext context, ForecastAlgorithm algorithm) {
        CalculationContext currentContext = context;
        for (PointsCalculationRule rule : rules) {
            currentContext = rule.calculatePoints(currentContext, algorithm);
        }
        return currentContext;
    }
}
