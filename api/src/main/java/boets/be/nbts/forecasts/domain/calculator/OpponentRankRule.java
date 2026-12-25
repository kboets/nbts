package boets.be.nbts.forecasts.domain.calculator;

import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * This rule calculates points based on the rank of the opponent team.
 * The rank is the one of the round in which the match was played, see {@link #getOpponentRankFromMatch}.
 * If the team wins or draws, the points awarded are equal to the amount of teams minus the rank of the opponent team.
 * ex if there are 20 teams and the opponent is ranked 5th, the team will get 15 points.
 * If the team loses, the points deducted are equal to the rank of the opponent team.
 * ex if there are 20 teams and the opponent is ranked 5th, the team will lose 5 points.
 */
@Component
@Order(2)
public class OpponentRankRule implements PointsCalculationRule {

    @Override
    public CalculationContext calculatePoints(CalculationContext context) {
        int points = 0;
        int totalTeams = context.totalTeams();
        for (Result match : context.previousResults()) {
            int opponentRank = getOpponentRankFromMatch(match, context);
            if (isHomeMatch(match, context.team())) {
                points += calculateHomeRankPoints(match, totalTeams, opponentRank);
            } else {
                points += calculateAwayRankPoints(match, totalTeams, opponentRank);
            }
        }
        return context.withOpponentRankScore(points);
    }

    static int calculateHomeRankPoints(Result match, int totalTeams, int opponentRank) {
        return match.homeTeamHasLost() ? -opponentRank : totalTeams - opponentRank;
    }

    static int calculateAwayRankPoints(Result match, int totalTeams, int opponentRank) {
        return match.homeTeamHasLost() || !match.homeTeamHasWon() ? totalTeams - opponentRank : -opponentRank;
    }

    /**
     * The rank of the opponent in the standings stored for the round of the match. When none are stored for that round
     * (or the opponent is not in them), the standings of the closest round are used; of two equally close rounds the
     * earlier one, as it does not contain the result of the match itself.
     * @return the rank, or 0 when the opponent is in none of the stored standings
     */
    static int getOpponentRankFromMatch(Result match, CalculationContext context) {
        String opponentTeam = match.awayTeam().equals(context.team()) ? match.homeTeam() : match.awayTeam();
        return context.standingsPerRound().stream()
                .sorted(Comparator.comparingInt((RoundStandings stored) -> Math.abs(stored.round() - match.round()))
                        .thenComparingInt(RoundStandings::round))
                .flatMap(stored -> findRank(opponentTeam, stored.standings()).stream())
                .findFirst()
                .orElse(0);
    }

    private static Optional<Integer> findRank(String team, List<Standing> standings) {
        return standings.stream()
                .filter(standing -> standing.teamName().equals(team))
                .map(Standing::rank)
                .findFirst();
    }
}
