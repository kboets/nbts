package boets.be.nbts.results.domain;

import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.web.ResultClient;
import boets.be.nbts.results.web.RoundClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResultService {

    private final ResultClient resultClientService;
    private final RoundClient roundClientService;
    private final CurrentRoundRepository currentRoundRepository;
    private final ResultsRepository resultsRepository;

    @Cacheable(value = "results", key = "#leagueId + ':' + #season")
    public List<Result> getResultsByLeagueAndSeason(int leagueId, int season) {
        // get the current round (persisted per day and league)
        int currentRound = getCurrentRound(leagueId, season);
        ResultsId id = new ResultsId(leagueId, season, currentRound);

        // results already persisted for this league, season and current round
        if (currentRound > 0) {
            var storedResults = resultsRepository.findById(id);
            if (storedResults.isPresent()) {
                log.debug("Using stored results for league {}, season {} and round {}", leagueId, season, currentRound);
                return storedResults.get().results();
            }
        }

        log.debug("Fetching results for league {} and season {}", leagueId, season);
        // Call the ResultClient to fetch results
        List<Result> resultsByLeagueAndSeason = resultClientService.getResultsByLeagueAndSeason(leagueId, season);
        // Mark the current round in the results
        resultsByLeagueAndSeason = resultClientService.markCurrentRound(resultsByLeagueAndSeason, currentRound);
        if (currentRound > 0 && resultsByLeagueAndSeason != null && !resultsByLeagueAndSeason.isEmpty()) {
            resultsRepository.save(new ResultsEntity(id, resultsByLeagueAndSeason));
        }
        return resultsByLeagueAndSeason;
    }

    private int getCurrentRound(int leagueId, int season) {
        CurrentRoundId id = new CurrentRoundId(LocalDate.now(), leagueId);
        return currentRoundRepository.findById(id)
                .map(CurrentRoundEntity::round)
                .orElseGet(() -> {
                    int round = roundClientService.getRoundByLeagueAndSeason(leagueId, season);
                    if (round > 0) {
                        currentRoundRepository.save(new CurrentRoundEntity(id, round));
                    }
                    return round;
                });
    }
}
