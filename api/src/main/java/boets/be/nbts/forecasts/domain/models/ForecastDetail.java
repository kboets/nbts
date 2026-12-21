package boets.be.nbts.forecasts.domain.models;

import java.time.LocalDate;

/**
 * The forecast of one team for its next match.
 * @param matchId - the id of the next match (the result id), or null for forecasts stored before it was kept
 */
public record ForecastDetail(LocalDate nextMatchDate, String nextMatchHomeTeam, String team, String opponent,
                             int teamScore, int opponentRankScore, int totalOwnPoints, Integer totalOpponentPoints,
                             int totalPoints, String calculationHtml, Integer matchId) {

    /**
     * A forecast detail without the id of the next match.
     */
    public ForecastDetail(LocalDate nextMatchDate, String nextMatchHomeTeam, String team, String opponent,
                          int teamScore, int opponentRankScore, int totalOwnPoints, Integer totalOpponentPoints,
                          int totalPoints, String calculationHtml) {
        this(nextMatchDate, nextMatchHomeTeam, team, opponent, teamScore, opponentRankScore, totalOwnPoints,
                totalOpponentPoints, totalPoints, calculationHtml, null);
    }

    public ForecastDetail withTotalOpponentPoints(int totalOpponentPoints) {
        return new ForecastDetail(
                nextMatchDate,
                nextMatchHomeTeam,
                team,
                opponent,
                teamScore,
                opponentRankScore,
                totalOwnPoints,
                totalOpponentPoints,
                totalOwnPoints - totalOpponentPoints,
                calculationHtml,
                matchId);
    }

    public ForecastDetail withCalculationHtml(String calculationHtml) {
        return new ForecastDetail(nextMatchDate, nextMatchHomeTeam, team, opponent, teamScore, opponentRankScore,
                totalOwnPoints, totalOpponentPoints, totalPoints, calculationHtml, matchId);
    }
}
