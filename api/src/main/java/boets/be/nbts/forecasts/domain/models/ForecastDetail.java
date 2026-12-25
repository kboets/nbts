package boets.be.nbts.forecasts.domain.models;

import java.time.LocalDate;

/**
 * The forecast of one team for its next match.
 * @param matchId      - the id of the next match (the result id), or null for forecasts stored before it was kept
 * @param teamRank     - the rank of the team in the round of the next match, or null when unknown or for forecasts
 *                     stored before it was kept
 * @param opponentRank - the rank of the opponent in the round of the next match, or null as for teamRank
 */
public record ForecastDetail(LocalDate nextMatchDate, String nextMatchHomeTeam, String team, String opponent,
                             int teamScore, int opponentRankScore, int totalOwnPoints, Integer totalOpponentPoints,
                             int totalPoints, String calculationHtml, Integer matchId,
                             Integer teamRank, Integer opponentRank) {

    /**
     * A forecast detail without the id of the next match and the ranks.
     */
    public ForecastDetail(LocalDate nextMatchDate, String nextMatchHomeTeam, String team, String opponent,
                          int teamScore, int opponentRankScore, int totalOwnPoints, Integer totalOpponentPoints,
                          int totalPoints, String calculationHtml) {
        this(nextMatchDate, nextMatchHomeTeam, team, opponent, teamScore, opponentRankScore, totalOwnPoints,
                totalOpponentPoints, totalPoints, calculationHtml, null, null, null);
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
                matchId,
                teamRank,
                opponentRank);
    }

    public ForecastDetail withRanks(Integer teamRank, Integer opponentRank) {
        return new ForecastDetail(nextMatchDate, nextMatchHomeTeam, team, opponent, teamScore, opponentRankScore,
                totalOwnPoints, totalOpponentPoints, totalPoints, calculationHtml, matchId, teamRank,
                opponentRank);
    }

    public ForecastDetail withCalculationHtml(String calculationHtml) {
        return new ForecastDetail(nextMatchDate, nextMatchHomeTeam, team, opponent, teamScore, opponentRankScore,
                totalOwnPoints, totalOpponentPoints, totalPoints, calculationHtml, matchId, teamRank,
                opponentRank);
    }
}
