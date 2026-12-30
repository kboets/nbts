package boets.be.nbts.forecasts.domain.algorithm;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The points the calculation rules award, stored under a unique name.
 *
 * @param name      - the key of the algorithm
 * @param homeMatch - the basic points of a previous home match
 * @param awayMatch - the basic points of a previous away match
 * @param nextMatch - the points for playing the next match at home or away
 * @param booster   - the extra points of the two most recent home matches and the two most recent away matches
 */
@Document(collection = "forecast_algorithms")
public record ForecastAlgorithm(@Id String name, MatchPoints homeMatch, MatchPoints awayMatch,
                                NextMatchPoints nextMatch, BoosterPoints booster) {

    public static final String INITIAL = "initial";

    /**
     * The first algorithm, as it is stored when the database does not contain it yet.
     */
    public static ForecastAlgorithm initial() {
        return new ForecastAlgorithm(INITIAL,
                new MatchPoints(20, 5, -10),
                new MatchPoints(30, 10, -5),
                new NextMatchPoints(10, -10),
                new BoosterPoints(20, 10));
    }

    /**
     * The points are added as they are: use a negative number to deduct points.
     */
    public record MatchPoints(int win, int draw, int loss) {}

    /**
     * The points are added as they are: use a negative number to deduct points.
     */
    public record NextMatchPoints(int home, int away) {}

    /**
     * The points are added when the match was won and deducted when it was lost.
     */
    public record BoosterPoints(int firstMatch, int secondMatch) {

        /**
         * @param index - the position of the match, starting at 1
         * @return the points, or 0 from the third match on
         */
        public int forMatch(int index) {
            return switch (index) {
                case 1 -> firstMatch;
                case 2 -> secondMatch;
                default -> 0;
            };
        }
    }
}
