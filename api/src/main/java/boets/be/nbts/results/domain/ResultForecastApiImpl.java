package boets.be.nbts.results.domain;

import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
class ResultForecastApiImpl implements ResultForecastApi {

    private final ResultService resultService;
    private final StandingService standingService;


    @Override
    public List<Result> getResultsForForecasting(int leagueId, int season) {
        return resultService.getResultsByLeagueAndSeason(leagueId, season);
    }

    @Override
    public List<Standing> getStandingsForForecasting(int leagueId, int season, int round) {
        return standingService.getStandingsByLeagueSeasonAndRound(leagueId, season, round);
    }

    @Override
    public Optional<List<Standing>> findStoredStandings(int leagueId, int season, int round) {
        return standingService.findStoredStandings(leagueId, season, round);
    }

    @Override
    public List<RoundStandings> findStoredStandingsPerRound(int leagueId, int season) {
        return standingService.findStoredStandingsPerRound(leagueId, season);
    }

    @Override
    public Optional<Result> getCurrentRound(int leagueId, int season) {
        List<Result> results = resultService.getResultsByLeagueAndSeason(leagueId, season);
        if (results.isEmpty()) {
            return Optional.empty();
        }
        return results.stream()
                .filter(Result::isCurrent)
                .findFirst();
    }
}
