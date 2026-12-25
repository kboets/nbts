package boets.be.nbts.results.domain.models;

import java.util.List;

/**
 * The standings of a league as stored for a given round: the ranking when that round was the current round, or the
 * next round to play.
 */
public record RoundStandings(int round, List<Standing> standings) {
}
