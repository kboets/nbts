package boets.be.nbts.forecasts.review;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;

/**
 * How a set of reviewed forecasts turned out.
 *
 * @param reviewed    - all reviews, played or not
 * @param played      - the reviews of matches that were played: wins + draws + losses
 * @param wins        - the successes
 * @param draws       - fails on a draw
 * @param losses      - fails on a loss
 * @param notPlayed   - matches cancelled, abandoned or still not played after the maximum age
 * @param successRate - wins as a percentage of the played matches (one decimal), or null when none was played
 */
public record OutcomeCounts(int reviewed, int played, int wins, int draws, int losses, int notPlayed,
                            BigDecimal successRate) {

    static OutcomeCounts of(Collection<ForecastReview> reviews) {
        int wins = count(reviews, MatchOutcome.WIN);
        int draws = count(reviews, MatchOutcome.DRAW);
        int losses = count(reviews, MatchOutcome.LOSS);
        int played = wins + draws + losses;
        BigDecimal successRate = played == 0 ? null
                : BigDecimal.valueOf(wins * 100L).divide(BigDecimal.valueOf(played), 1, RoundingMode.HALF_UP);
        return new OutcomeCounts(reviews.size(), played, wins, draws, losses,
                count(reviews, MatchOutcome.NOT_PLAYED), successRate);
    }

    private static int count(Collection<ForecastReview> reviews, MatchOutcome outcome) {
        return (int) reviews.stream().filter(review -> review.outcome() == outcome).count();
    }
}
