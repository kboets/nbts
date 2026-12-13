package boets.be.nbts.forecasts.domain;

import boets.be.nbts.datacollector.models.ForecastRawData;
import boets.be.nbts.forecasts.domain.calculator.CalculationContext;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.results.domain.models.Result;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@Getter
@RequiredArgsConstructor
public class ForecastService {

    private final ConcurrentHashMap<ForecastRound, List<Forecast>> forecastCache = new ConcurrentHashMap<>();
    public static final int TOP_FORECAST_MIN_POINTS = 100;

    private final ForecastRepository forecastRepository;

    /**
     * Get all forecast details with more than {@value #TOP_FORECAST_MIN_POINTS} total points, highest first.
     * Each returned forecast contains exactly one forecast detail.
     */
    public Page<Forecast> getTopForecasts(Pageable pageable) {
        return forecastRepository.findForecastDetailsAbovePoints(TOP_FORECAST_MIN_POINTS, pageable);
    }

    /**
     * Get the forecast detail with the highest total points of every round, highest first.
     * Each returned forecast contains exactly one forecast detail.
     */
    public Page<Forecast> getHighestForecastPerRound(Pageable pageable) {
        return forecastRepository.findHighestForecastDetailPerRound(pageable);
    }

    /**
     * Get all forecast details of the next round of every league whose match is today or later,
     * highest total points first. Each returned forecast contains exactly one forecast detail.
     * @param minPoints - only forecasts with at least this many total points, or null for all forecasts
     */
    public Page<Forecast> getNextRoundForecasts(Integer minPoints, Pageable pageable) {
        return forecastRepository.findNextRoundForecastDetails(LocalDate.now(), minPoints, pageable);
    }

    public List<Forecast> getForecasts(int leagueId, int round, int season) {
        ForecastRound forecastRound = new ForecastRound(round, leagueId, season);
        var forecasts = forecastRepository.findById(forecastRound);
        if (forecasts.isPresent()) {
            return forecasts.get().forecasts();
        } else {
            return forecastCache.getOrDefault(forecastRound, List.of());
        }

    }

    public void saveForecast(ForecastRound forecastRound, List<Forecast> forecasts) {
        forecastCache.put(forecastRound, forecasts);
        ForecastEntity forecastEntity = new ForecastEntity(forecastRound, forecasts);
        forecastRepository.save(forecastEntity);
    }

    /**
     * Check if the forecast for the given league and round has already been calculated and stored in the database.
     * @param rawData - ForecastRawData containing the league and round information
     * @return true if the forecast has already been calculated, false otherwise
     */
    public boolean isForecastAlreadyCalculated(ForecastRawData rawData) {
        //Map<ForecastRound, List<Forecast>> forecastsCache = getForecastCache();
        //Set<ForecastRound> forecastRounds = forecastsCache.keySet();
        List<ForecastEntity> allEntities = forecastRepository.findAll();
        Set<ForecastRound> forecastRounds = allEntities.stream().map(ForecastEntity::id).collect(Collectors.toSet());
        Optional<ForecastRound> optionalForecastRound = forecastRounds.stream()
                .filter(forecastRound -> forecastRound.leagueId() == rawData.league().leagueId())
                .filter(forecastRound -> forecastRound.round()  == rawData.currentRound())
                .filter(forecastRound -> forecastRound.season() == rawData.league().season())
                .findFirst();
        return optionalForecastRound.isPresent();
    }

    public boolean currentRoundAlreadyStarted(ForecastRawData rawData) {
        // get all results for current round.
        List<Result> currentRoundResults = rawData.results().stream()
                .filter(result -> result.round() == rawData.currentRound())
                .toList();
        // if any of the results has not status NS, then the current round has already started and we should not forecast for this round.
        return currentRoundResults.stream().anyMatch(result -> !result.matchStatus().equals("NS"));
    }

    /**
     * Check if the results should be forecasted based on the current round and the number of available results.
     * There should be at least 6 finished results available before forecasting, and the current round should not be the last round.
     * @param results - List of results for a specific league
     * @return true if the results should be forecasted, false otherwise
     */
    public boolean canForecastResults(List<Result> results) {
        // check if current round is not last round, in that case no forecasts are needed anymore
        Result result = results.getLast();
        if (result == null || result.isCurrent()) {
            return false;
        }
        // check if at least 6 finished results are available before forecasting
        return hasEnoughResultsForForecasting(results);
    }

    /**
     * Prepare the data for forecasting by extracting the last 6 results for each team and the next match for each team.
     * @param rawData - ForecastRawData containing the results and standings for a specific league
     * @return List of CalculationContext objects containing the prepared data for forecasting
     */
    public List<CalculationContext> prepareDataForForecasting(ForecastRawData rawData) {
        // get unique teams for each league and prepare the data for forecasting
        Set<String> teams = rawData.results().stream()
                .flatMap(result -> Stream.of(result.homeTeam(), result.awayTeam()))
                .collect(Collectors.toSet());
        // get last 6 results for each team and prepare the data for forecasting
        List<CalculationContext> calculationContexts = new ArrayList<>();
        for (var team : teams) {
            var lastHomeResults = rawData.results().stream()
                    .filter(result -> result.homeTeam().equals(team))
                    .filter(result -> result.round() <= rawData.currentRound())
                    .filter(result -> result.matchStatus().equals("FT"))
                    .sorted(Comparator.comparing(Result::matchDate).reversed())
                    .limit(3)
                    .toList();
            var lastAwayResults = rawData.results().stream()
                    .filter(result -> result.awayTeam().equals(team))
                    .filter(result -> result.round() <= rawData.currentRound())
                    .filter(result -> result.matchStatus().equals("FT"))
                    .sorted(Comparator.comparing(Result::matchDate).reversed())
                    .limit(3)
                    .toList();

            List<Result> lastResults = new ArrayList<>();
            lastResults.addAll(lastHomeResults);
            lastResults.addAll(lastAwayResults);

            // next match is the current round match for the team, if it exists
            var nextMatch = rawData.results().stream()
                    .filter(result -> result.round() == rawData.currentRound())
                    .filter(result -> result.homeTeam().equals(team) || result.awayTeam().equals(team))
                    .findFirst()
                    .orElse(null);
            String opponent = nextMatch != null ? (nextMatch.homeTeam().equals(team) ? nextMatch.awayTeam() : nextMatch.homeTeam()) : null;
            int teamScore = 0;
            int opponentScore = 0;

            if (lastResults.size() >= 6) {
                CalculationContext calculationContext = new CalculationContext(teams.size(), team, opponent, teamScore, opponentScore, nextMatch, lastResults, rawData.standings());
                calculationContexts.add(calculationContext);
            }
        }

        return calculationContexts;
    }

    private boolean hasEnoughResultsForForecasting(List<Result> results) {
        var currentRound = results.stream().filter(Result::isCurrent).findFirst();
        return currentRound.filter(result -> result.round() >= 7).isPresent();
    }

    private Optional<Result> getNextRound(List<Result> results) {
        var currentRound = results.stream().filter(Result::isCurrent).findFirst();
        return currentRound.flatMap(result -> results.stream().filter(r -> r.round() == result.round() + 1).findFirst());
    }


}
