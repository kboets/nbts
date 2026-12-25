package boets.be.nbts.results;

import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;

import java.util.List;
import java.util.Optional;

public interface ResultForecastApi {

    List<Result> getResultsForForecasting(int leagueId, int season);

    /**
     * @return the standings for the given round: stored for that round, or else fetched now and stored for that round
     */
    List<Standing> getStandingsForForecasting(int leagueId, int season, int round);

    Optional<Result> getCurrentRound(int leagueId, int season);

    /**
     * @return all standings stored for the league and season, ordered by round, without fetching them; rounds for
     * which none were stored are missing
     */
    List<RoundStandings> findStoredStandingsPerRound(int leagueId, int season);
}
