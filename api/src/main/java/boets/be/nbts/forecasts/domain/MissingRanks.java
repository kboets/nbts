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
 * Looks up the ranks missing in stored forecasts and reviews, in the stored standings: those of the round, or else of
 * the closest round, like the forecasts themselves.
 * Made for one request or run: it reads the standings of a league and season at most once, and only when a rank is missing.
 */
@RequiredArgsConstructor
public class MissingRanks {

    private final ResultForecastApi resultForecastApi;
    private final Map<LeagueSeason, List<RoundStandings>> standingsPerLeague = new HashMap<>();

    /**
     * @return the detail with both ranks; a rank stays null when the team is in none of the stored standings
     */
    ForecastDetail fillIn(ForecastRound forecastRound, ForecastDetail detail) {
        if (detail.teamRank() != null && detail.opponentRank() != null) {
            return detail;
        }
        return detail.withRanks(
                rank(forecastRound, detail.team(), detail.teamRank()),
                rank(forecastRound, detail.opponent(), detail.opponentRank()));
    }

    /**
     * @param storedRank - the rank that was stored, or null when it is missing
     * @return the stored rank, or else the rank of the team in the stored standings; null when it is in none of them
     */
    public Integer rank(ForecastRound forecastRound, String team, Integer storedRank) {
        if (storedRank != null) {
            return storedRank;
        }
        List<RoundStandings> standings = standingsPerLeague.computeIfAbsent(
                new LeagueSeason(forecastRound.leagueId(), forecastRound.season()),
                league -> resultForecastApi.findStoredStandingsPerRound(league.leagueId(), league.season()));
        return RoundStandings.rankOf(team, forecastRound.round(), standings).orElse(null);
    }

    private record LeagueSeason(int leagueId, int season) {
    }
}
