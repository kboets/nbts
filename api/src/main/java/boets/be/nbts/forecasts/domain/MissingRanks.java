package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.RoundStandings;
import lombok.RequiredArgsConstructor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Looks up the ranks missing in forecasts stored before the ranks were kept, in the stored standings.
 * Made for one request: it reads the standings of a league and season at most once, and only when a rank is missing.
 */
@RequiredArgsConstructor
class MissingRanks {

    private final ResultForecastApi resultForecastApi;
    private final Map<LeagueSeason, List<RoundStandings>> standingsPerLeague = new HashMap<>();

    /**
     * @return the detail with both ranks; a rank stays null when the team is in none of the stored standings
     */
    ForecastDetail fillIn(ForecastRound forecastRound, ForecastDetail detail) {
        if (detail.teamRank() != null && detail.opponentRank() != null) {
            return detail;
        }
        List<RoundStandings> standings = standingsPerLeague.computeIfAbsent(
                new LeagueSeason(forecastRound.leagueId(), forecastRound.season()),
                league -> resultForecastApi.findStoredStandingsPerRound(league.leagueId(), league.season()));
        return detail.withRanks(
                rank(detail.teamRank(), detail.team(), forecastRound.round(), standings),
                rank(detail.opponentRank(), detail.opponent(), forecastRound.round(), standings));
    }

    private static Integer rank(Integer storedRank, String team, int round, List<RoundStandings> standings) {
        return storedRank != null ? storedRank : RoundStandings.rankOf(team, round, standings).orElse(null);
    }

    private record LeagueSeason(int leagueId, int season) {
    }
}
