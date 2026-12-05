package boets.be.nbts.results.domain;

import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.web.ResultClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResultService {

    private static final String NOT_STARTED = "NS";

    private final ResultClient resultClientService;
    private final RoundService roundService;
    private final ResultsRepository resultsRepository;

    @Cacheable(value = "results", key = "#leagueId + ':' + #season")
    public List<Result> getResultsByLeagueAndSeason(int leagueId, int season) {
        // get the current round (persisted per day and league)
        int currentRound = roundService.getCurrentRound(leagueId, season);

        // stored results are used when they were stored for the current round and are not outdated
        if (currentRound > 0) {
            List<ResultsEntity> storedRounds = resultsRepository.findByLeagueIdAndSeason(leagueId, season);
            boolean currentRoundStored = storedRounds.stream().anyMatch(entity -> entity.id().round() == currentRound);
            if (currentRoundStored && !hasOverdueMatches(storedRounds, currentRound)) {
                log.debug("Using stored results for league {}, season {} and round {}", leagueId, season, currentRound);
                return storedRounds.stream()
                        .sorted(Comparator.comparingInt(entity -> entity.id().round()))
                        .flatMap(entity -> entity.results().stream())
                        .toList();
            }
        }

        log.debug("Fetching results for league {} and season {}", leagueId, season);
        // Call the ResultClient to fetch results
        List<Result> resultsByLeagueAndSeason = resultClientService.getResultsByLeagueAndSeason(leagueId, season);
        // Mark the current round in the results
        resultsByLeagueAndSeason = resultClientService.markCurrentRound(resultsByLeagueAndSeason, currentRound);
        if (currentRound > 0 && resultsByLeagueAndSeason != null && !resultsByLeagueAndSeason.isEmpty()) {
            resultsRepository.saveAll(toEntitiesPerRound(leagueId, season, resultsByLeagueAndSeason));
        }
        return resultsByLeagueAndSeason;
    }

    /**
     * A match of a past or the current round that is still not started (NS) while its date has passed
     * has most likely been played since the results were stored: the stored results are outdated.
     */
    private static boolean hasOverdueMatches(List<ResultsEntity> storedRounds, int currentRound) {
        LocalDate today = LocalDate.now();
        return storedRounds.stream()
                .filter(entity -> entity.id().round() <= currentRound)
                .flatMap(entity -> entity.results().stream())
                .anyMatch(result -> NOT_STARTED.equals(result.matchStatus())
                        && result.matchDate() != null
                        && result.matchDate().isBefore(today));
    }

    /**
     * One entity per round, each holding only the results of that round.
     */
    private static List<ResultsEntity> toEntitiesPerRound(int leagueId, int season, List<Result> results) {
        return results.stream()
                .collect(Collectors.groupingBy(Result::round, LinkedHashMap::new, Collectors.toList()))
                .entrySet().stream()
                .map(round -> new ResultsEntity(new LeagueSeasonRoundId(leagueId, season, round.getKey()), round.getValue()))
                .toList();
    }
}
