package boets.be.nbts.forecasts.review;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDate;

/**
 * The review of the forecast of one team: the forecast compared with the actual result of the match.
 *
 * @param matchId        - the id of the match (the result id), or null when the match was not found
 * @param home           - true if the team played at home
 * @param teamRank       - the rank of the team in the standings the forecast used, or null when unknown
 * @param opponentRank   - the rank of the opponent in the standings the forecast used, or null when unknown
 * @param forecastPoints - the total points of the forecast (own points minus the opponent's points)
 * @param teamGoals      - the goals of the team, or null when the match was not played
 * @param opponentGoals  - the goals of the opponent, or null when the match was not played
 * @param success        - true if the team won, false on a draw or a loss, null when the match was not played
 */
@Document(collection = "forecast_reviews")
public record ForecastReview(@Id ForecastReviewId id, String leagueName, String countryCode, Integer matchId,
                             LocalDate matchDate, String team, String opponent, boolean home,
                             Integer teamRank, Integer opponentRank, int forecastPoints,
                             Integer teamGoals, Integer opponentGoals, MatchOutcome outcome, Boolean success,
                             Instant reviewedAt) {

    ForecastReview withRanks(Integer teamRank, Integer opponentRank) {
        return new ForecastReview(id, leagueName, countryCode, matchId, matchDate, team, opponent, home, teamRank,
                opponentRank, forecastPoints, teamGoals, opponentGoals, outcome, success, reviewedAt);
    }
}
