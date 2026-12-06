package boets.be.nbts.results.domain;

import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.web.ResultClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ResultService {

    private static final String NOT_STARTED = "NS";

    private final ResultClient resultClientService;
    private final RoundService roundService;
    private final ResultsRepository resultsRepository;
    private final Duration overdueRefreshInterval;

    public ResultService(ResultClient resultClientService, RoundService roundService, ResultsRepository resultsRepository,
                         @Value("${nbts.results.overdue-refresh-interval:3h}") String overdueRefreshInterval) {
        this.resultClientService = resultClientService;
        this.roundService = roundService;
        this.resultsRepository = resultsRepository;
        this.overdueRefreshInterval = DurationStyle.detectAndParse(overdueRefreshInterval);
    }

    @Cacheable(value = "results", key = "#leagueId + ':' + #season")
    public List<Result> getResultsByLeagueAndSeason(int leagueId, int season) {
        // get the current round (persisted per day and league)
        int currentRound = roundService.getCurrentRound(leagueId, season);

        // stored results are used when they were stored for the current round and are not outdated
        if (currentRound > 0) {
            List<ResultsEntity> storedRounds = resultsRepository.findByLeagueIdAndSeason(leagueId, season);
            boolean currentRoundStored = storedRounds.stream().anyMatch(entity -> entity.id().round() == currentRound);
            if (currentRoundStored && !isOutdated(storedRounds, currentRound)) {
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
            resultsRepository.saveAll(toEntitiesPerRound(leagueId, season, resultsByLeagueAndSeason, Instant.now()));
        }
        return resultsByLeagueAndSeason;
    }

    /**
     * Stored results are outdated when a past or the current round has an overdue match: still not started (NS)
     * while its date has passed, so it has most likely been played since. To protect the daily API budget
     * (an overdue match may stay NS, e.g. when it is abandoned), such a round is fetched again at most once
     * per overdue refresh interval.
     */
    private boolean isOutdated(List<ResultsEntity> storedRounds, int currentRound) {
        LocalDate today = LocalDate.now();
        Instant refreshBefore = Instant.now().minus(overdueRefreshInterval);
        return storedRounds.stream()
                .filter(entity -> entity.id().round() <= currentRound)
                .filter(entity -> entity.fetchedAt() == null || entity.fetchedAt().isBefore(refreshBefore))
                .flatMap(entity -> entity.results().stream())
                .anyMatch(result -> NOT_STARTED.equals(result.matchStatus())
                        && result.matchDate() != null
                        && result.matchDate().isBefore(today));
    }

    /**
     * One entity per round, each holding only the results of that round.
     */
    private static List<ResultsEntity> toEntitiesPerRound(int leagueId, int season, List<Result> results, Instant fetchedAt) {
        return results.stream()
                .collect(Collectors.groupingBy(Result::round, LinkedHashMap::new, Collectors.toList()))
                .entrySet().stream()
                .map(round -> new ResultsEntity(new LeagueSeasonRoundId(leagueId, season, round.getKey()), round.getValue(), fetchedAt))
                .toList();
    }
}
