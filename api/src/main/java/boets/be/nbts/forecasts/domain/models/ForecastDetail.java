package boets.be.nbts.forecasts.domain.models;

import java.time.LocalDate;

public record ForecastDetail(LocalDate nextMatchDate, String nextMatchHomeTeam, String team, String opponent,
                             int teamScore, int opponentRankScore, int totalOwnPoints, Integer totalOpponentPoints,
                             int totalPoints, String calculationHtml) {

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
                calculationHtml);
    }

    public ForecastDetail withCalculationHtml(String calculationHtml) {
        return new ForecastDetail(nextMatchDate, nextMatchHomeTeam, team, opponent, teamScore, opponentRankScore,
                totalOwnPoints, totalOpponentPoints, totalPoints, calculationHtml);
    }
}
