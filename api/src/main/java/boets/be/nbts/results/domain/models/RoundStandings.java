package boets.be.nbts.results.domain.models;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The standings of a league as stored for a given round: the ranking when that round was the current round, or the
 * next round to play.
 */
public record RoundStandings(int round, List<Standing> standings) {

    /**
     * The rank of a team in the standings stored for the given round. When none are stored for that round (or the team
     * is not in them), the standings of the closest round are used; of two equally close rounds the earlier one, as it
     * does not contain the results of the given round itself.
     * @return the rank, or empty when the team is in none of the standings
     */
    public static Optional<Integer> rankOf(String team, int round, List<RoundStandings> standingsPerRound) {
        return standingsPerRound.stream()
                .sorted(Comparator.comparingInt((RoundStandings stored) -> Math.abs(stored.round() - round))
                        .thenComparingInt(RoundStandings::round))
                .flatMap(stored -> stored.standings().stream())
                .filter(standing -> standing.teamName().equals(team))
                .map(Standing::rank)
                .findFirst();
    }
}
