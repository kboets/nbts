package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.ingestion.ForecastRawData;
import boets.be.nbts.forecasts.domain.calculator.CalculationContext;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.results.domain.models.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class ForecastService {

    public static final int TOP_FORECAST_MIN_POINTS = 100;
    /** Match statuses (API-Football) of a match that is not being played and has not been played. */
    private static final Set<String> NOT_STARTED_STATUSES = Set.of("TBD", "NS", "PST", "CANC");

    private final ForecastRepository forecastRepository;
    private final ForecastCalculator forecastCalculator;

    /**
     * Forecast the current round of a league, unless that is not needed or not possible:
     * the round is already forecasted, it has already started, or there are not enough results yet.
     * @param rawData - ForecastRawData containing the collected data of a specific league
     */
    public void forecastCurrentRound(ForecastRawData rawData) {
        //A. check if the current round is already forecasted
        if (isForecastAlreadyCalculated(rawData)) {
            log.debug("[FORECASTS] Forecast already calculated for league {} and round {}, skipping forecasting", rawData.league().name(), rawData.currentRound());
            return;
        }
        //B. check if the current round has already started
        if (currentRoundAlreadyStarted(rawData)) {
            log.info("[FORECASTS] Current round {} of league {} has already started, skipping forecasting", rawData.currentRound(), rawData.league().name());
            return;
        }
        //C. check if there are enough results to forecast
        if (!canForecastResults(rawData.results())) {
            log.info("[FORECASTS] Not enough results to forecast for league {} and round {}, skipping forecasting", rawData.league().name(), rawData.currentRound());
            return;
        }
        createForecast(rawData);
    }

    /**
     * Calculate the forecast of the current round of a league and store it.
     * @param rawData - ForecastRawData containing the collected data of a specific league
     * @return the stored forecast, or empty when no team has enough results and a match in the current round
     */
    public Optional<Forecast> createForecast(ForecastRawData rawData) {
        List<CalculationContext> calculationContexts = prepareDataForForecasting(rawData);
        if (calculationContexts.isEmpty()) {
            log.info("[FORECASTS] No team of league {} has enough results and a match in round {}, skipping forecasting", rawData.league().name(), rawData.currentRound());
            return Optional.empty();
        }
        Forecast forecast = forecastCalculator.calculate(rawData.league(), calculationContexts);
        ForecastRound forecastRound = new ForecastRound(forecast.round(), rawData.league().leagueId(), rawData.league().season());
        saveForecast(forecastRound, List.of(forecast));
        log.info("[FORECASTS] Forecast successful created for league and round : {}, {}", rawData.league().name(), forecast.round());
        return Optional.of(forecast);
    }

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
        return forecastRepository.findById(new ForecastRound(round, leagueId, season))
                .map(ForecastEntity::forecasts)
                .orElse(List.of());
    }

    public void saveForecast(ForecastRound forecastRound, List<Forecast> forecasts) {
        ForecastEntity forecastEntity = new ForecastEntity(forecastRound, forecasts);
        forecastRepository.save(forecastEntity);
    }

    /**
     * Check if the forecast for the given league and round has already been calculated and stored in the database.
     * @param rawData - ForecastRawData containing the league and round information
     * @return true if the forecast has already been calculated, false otherwise
     */
    public boolean isForecastAlreadyCalculated(ForecastRawData rawData) {
        ForecastRound forecastRound = new ForecastRound(rawData.currentRound(), rawData.league().leagueId(), rawData.league().season());
        return forecastRepository.existsById(forecastRound);
    }

    /**
     * Check if a match of the current round has already started (or been played).
     * A round that has started is not forecasted anymore: its played matches would end up in the results used to
     * forecast the round itself. Postponed and cancelled matches do not count as started.
     * @param rawData - ForecastRawData containing the results and the current round of a specific league
     * @return true if at least one match of the current round has started, false otherwise
     */
    public boolean currentRoundAlreadyStarted(ForecastRawData rawData) {
        return rawData.results().stream()
                .filter(result -> result.round() == rawData.currentRound())
                .anyMatch(result -> result.matchStatus() != null && !NOT_STARTED_STATUSES.contains(result.matchStatus()));
    }

    /**
     * Check if the results should be forecasted based on the current round and the number of available results.
     * There should be at least 6 finished results available before forecasting, and the current round should not be the last round.
     * @param results - List of results for a specific league
     * @return true if the results should be forecasted, false otherwise
     */
    public boolean canForecastResults(List<Result> results) {
        // check if current round is not last round, in that case no forecasts are needed anymore
        if (results == null || results.isEmpty()) {
            return false;
        }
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

            // a team without a match in the current round (bye, match moved to another round) has nothing to forecast
            if (nextMatch == null) {
                continue;
            }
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


}
