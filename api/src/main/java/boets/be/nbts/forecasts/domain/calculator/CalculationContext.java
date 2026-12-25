package boets.be.nbts.forecasts.domain.calculator;

import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;

import java.util.List;
import java.util.Optional;

/**
 * @param standingsPerRound - all standings stored for the season, including those for the round to forecast; used to
 *                            rank the opponents of the previous matches
 */
public record CalculationContext(int totalTeams, String team, String opponent, int teamScore, int opponentRankScore, Result nextMatch, List<Result> previousResults, List<RoundStandings> standingsPerRound, String calculationHtml) {

    public CalculationContext(int totalTeams, String team, String opponent, int teamScore, int opponentRankScore, Result nextMatch, List<Result> previousResults, List<RoundStandings> standingsPerRound) {
        this(totalTeams, team, opponent, teamScore, opponentRankScore, nextMatch, previousResults, standingsPerRound, "");
    }

    /**
     * The rank of a team in the given round, or in the closest round with stored standings.
     * @see RoundStandings#rankOf
     */
    public Optional<Integer> rankOf(String team, int round) {
        return RoundStandings.rankOf(team, round, standingsPerRound);
    }

    public CalculationContext withTeamScore(int teamScore) {
        return new CalculationContext(
                totalTeams,
                team,
                opponent,
                teamScore + this.teamScore,
                opponentRankScore,
                nextMatch,
                previousResults,
                standingsPerRound,
                calculationHtml
        );
    }

    public CalculationContext withOpponentRankScore(int opponentRankScore) {
        return new CalculationContext(
                totalTeams,
                team,
                opponent,
                teamScore,
                opponentRankScore + this.opponentRankScore,
                nextMatch,
                previousResults,
                standingsPerRound,
                calculationHtml
        );
    }

    public CalculationContext withCalculationHtml(String calculationHtml) {
        return new CalculationContext(totalTeams, team, opponent, teamScore, opponentRankScore,
                nextMatch, previousResults, standingsPerRound, calculationHtml);
    }
}
