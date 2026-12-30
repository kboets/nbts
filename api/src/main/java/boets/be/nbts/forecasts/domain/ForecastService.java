package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.ingestion.ForecastRawData;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithmService;
import boets.be.nbts.forecasts.domain.calculator.CalculationContext;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.ResultForecastApi;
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
    /** The first round that is forecasted: by then every team has played 3 home and 3 away matches. */
    public static final int FIRST_ROUND_TO_FORECAST = 7;

    private final ForecastRepository forecastRepository;
    private final ForecastCalculator forecastCalculator;
    private final ResultForecastApi resultForecastApi;
    private final ForecastAlgorithmService forecastAlgorithmService;

    /**
     * Forecast the round to forecast of a league with every algorithm, unless that is not needed or not possible:
     * the round is already forecasted with all algorithms, it has already started, or there are not enough results yet.
     * @param rawData - ForecastRawData containing the collected data of a specific league
     */
    public void forecastRound(ForecastRawData rawData) {
        //A. check if the round is already forecasted
        if (isForecastAlreadyCalculated(rawData)) {
            log.debug("[FORECASTS] Forecast already calculated for league {} and round {}, skipping forecasting", rawData.league().name(), rawData.roundToForecast());
            return;
        }
        //B. check if the round has already started
        if (roundAlreadyStarted(rawData)) {
            log.info("[FORECASTS] Round {} of league {} has already started, skipping forecasting", rawData.roundToForecast(), rawData.league().name());
            return;
        }
        //C. check if there are enough results to forecast
        if (!canForecastRound(rawData)) {
            log.info("[FORECASTS] Not enough results to forecast for league {} and round {}, skipping forecasting", rawData.league().name(), rawData.roundToForecast());
            return;
        }
        createForecasts(rawData);
    }

    /**
     * Calculate and store the forecast of the round to forecast of a league, with every stored algorithm that has no
     * forecast of the round yet. Stored forecasts are left alone.
     * @param rawData - ForecastRawData containing the collected data of a specific league
     * @return the forecasts created, one per algorithm; empty when all algorithms have a forecast already, or when no
     * team has enough results and a match in the round
     */
    public List<Forecast> createForecasts(ForecastRawData rawData) {
        List<ForecastAlgorithm> algorithms = findAlgorithmsWithoutForecast(rawData.league(), rawData.roundToForecast());
        if (algorithms.isEmpty()) {
            return List.of();
        }
        List<CalculationContext> calculationContexts = prepareDataForForecasting(rawData);
        if (calculationContexts.isEmpty()) {
            log.info("[FORECASTS] No team of league {} has enough results and a match in round {}, skipping forecasting", rawData.league().name(), rawData.roundToForecast());
            return List.of();
        }
        List<Forecast> forecasts = new ArrayList<>();
        for (ForecastAlgorithm algorithm : algorithms) {
            Forecast forecast = forecastCalculator.calculate(rawData.league(), calculationContexts, algorithm);
            saveForecast(forecastRound(algorithm, rawData.league(), forecast.round()), List.of(forecast));
            log.info("[FORECASTS] Forecast successful created for league, round and algorithm : {}, {}, {}", rawData.league().name(), forecast.round(), algorithm.name());
            forecasts.add(forecast);
        }
        return forecasts;
    }

    /**
     * Get all forecast details of an algorithm with more than {@value #TOP_FORECAST_MIN_POINTS} total points, highest first.
     * Each returned forecast contains exactly one forecast detail.
     */
    public Page<Forecast> getTopForecasts(String algorithm, Pageable pageable) {
        return withRanks(forecastRepository.findForecastDetailsAbovePoints(algorithm, TOP_FORECAST_MIN_POINTS, pageable));
    }

    /**
     * Get the forecast detail with the highest total points of every round of an algorithm, highest first.
     * Each returned forecast contains exactly one forecast detail.
     */
    public Page<Forecast> getHighestForecastPerRound(String algorithm, Pageable pageable) {
        return withRanks(forecastRepository.findHighestForecastDetailPerRound(algorithm, pageable));
    }

    /**
     * Get all forecast details of an algorithm of the next round of every league whose match is today or later,
     * highest total points first. Each returned forecast contains exactly one forecast detail.
     * @param minPoints - only forecasts with at least this many total points, or null for all forecasts
     */
    public Page<Forecast> getNextRoundForecasts(String algorithm, Integer minPoints, Pageable pageable) {
        return withRanks(forecastRepository.findNextRoundForecastDetails(algorithm, LocalDate.now(), minPoints, pageable));
    }

    private Page<Forecast> withRanks(Page<RoundForecastDetail> details) {
        MissingRanks missingRanks = new MissingRanks(resultForecastApi);
        return details.map(detail ->
                detail.toForecast(missingRanks.fillIn(detail.forecastRound(), detail.forecastDetail())));
    }

    public List<Forecast> getForecasts(String algorithm, int leagueId, int round, int season) {
        ForecastRound forecastRound = new ForecastRound(algorithm, round, leagueId, season);
        MissingRanks missingRanks = new MissingRanks(resultForecastApi);
        return forecastRepository.findById(forecastRound)
                .map(ForecastEntity::forecasts)
                .orElse(List.of()).stream()
                .map(forecast -> forecast.withForecastDetails(forecast.forecastDetails().stream()
                        .map(detail -> missingRanks.fillIn(forecastRound, detail))
                        .toList()))
                .toList();
    }

    public void saveForecast(ForecastRound forecastRound, List<Forecast> forecasts) {
        ForecastEntity forecastEntity = new ForecastEntity(forecastRound, forecasts);
        forecastRepository.save(forecastEntity);
    }

    /**
     * Check if the forecasts for the given league and round have already been calculated with every stored algorithm.
     * @param rawData - ForecastRawData containing the league and round information
     * @return true if no algorithm misses its forecast, false otherwise
     */
    public boolean isForecastAlreadyCalculated(ForecastRawData rawData) {
        return isForecastAlreadyCalculated(rawData.league(), rawData.roundToForecast());
    }

    /**
     * Check if the forecasts for the given league and round have already been calculated with every stored algorithm.
     */
    public boolean isForecastAlreadyCalculated(ForecastLeague league, int round) {
        return findAlgorithmsWithoutForecast(league, round).isEmpty();
    }

    private List<ForecastAlgorithm> findAlgorithmsWithoutForecast(ForecastLeague league, int round) {
        return forecastAlgorithmService.getAlgorithms().stream()
                .filter(algorithm -> !forecastRepository.existsById(forecastRound(algorithm, league, round)))
                .toList();
    }

    private static ForecastRound forecastRound(ForecastAlgorithm algorithm, ForecastLeague league, int round) {
        return new ForecastRound(algorithm.name(), round, league.leagueId(), league.season());
    }

    /**
     * Check if a match of the round to forecast has already started (or been played).
     * A round that has started is not forecasted anymore: its played matches would end up in the results used to
     * forecast the round itself. Postponed and cancelled matches do not count as started.
     * @param rawData - ForecastRawData containing the results and the round to forecast of a specific league
     * @return true if at least one match of the round has started, false otherwise
     */
    public boolean roundAlreadyStarted(ForecastRawData rawData) {
        return rawData.results().stream()
                .filter(result -> result.round() == rawData.roundToForecast())
                .anyMatch(ForecastRoundSelector::hasStarted);
    }

    /**
     * Check if the round can be forecasted: there are results, and it is round {@value #FIRST_ROUND_TO_FORECAST} or
     * later, so every team has played 3 home and 3 away matches before.
     * @param rawData - ForecastRawData containing the results and the round to forecast of a specific league
     * @return true if the round can be forecasted, false otherwise
     */
    public boolean canForecastRound(ForecastRawData rawData) {
        return rawData.results() != null && !rawData.results().isEmpty()
                && rawData.roundToForecast() >= FIRST_ROUND_TO_FORECAST;
    }

    /**
     * Prepare the data for forecasting by extracting the last 6 results for each team and the next match for each team.
     * @param rawData - ForecastRawData containing the results and standings per round for a specific league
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
            // next match is the current round match for the team, if it exists
            var nextMatch = rawData.results().stream()
                    .filter(result -> result.round() == rawData.roundToForecast())
                    .filter(result -> result.homeTeam().equals(team) || result.awayTeam().equals(team))
                    .findFirst()
                    .orElse(null);
            // a team without a match in the current round (bye, match moved to another round) has nothing to forecast
            if (nextMatch == null) {
                continue;
            }
            var lastHomeResults = rawData.results().stream()
                    .filter(result -> result.homeTeam().equals(team))
                    .filter(result -> isPlayedBefore(result, nextMatch, rawData.roundToForecast()))
                    .filter(result -> result.matchStatus().equals("FT"))
                    .sorted(Comparator.comparing(Result::matchDate).reversed())
                    .limit(3)
                    .toList();
            var lastAwayResults = rawData.results().stream()
                    .filter(result -> result.awayTeam().equals(team))
                    .filter(result -> isPlayedBefore(result, nextMatch, rawData.roundToForecast()))
                    .filter(result -> result.matchStatus().equals("FT"))
                    .sorted(Comparator.comparing(Result::matchDate).reversed())
                    .limit(3)
                    .toList();

            List<Result> lastResults = new ArrayList<>();
            lastResults.addAll(lastHomeResults);
            lastResults.addAll(lastAwayResults);

            String opponent = nextMatch.homeTeam().equals(team) ? nextMatch.awayTeam() : nextMatch.homeTeam();
            int teamScore = 0;
            int opponentScore = 0;

            if (lastResults.size() >= 6) {
                CalculationContext calculationContext = new CalculationContext(teams.size(), team, opponent, teamScore, opponentScore, nextMatch, lastResults, rawData.standingsPerRound());
                calculationContexts.add(calculationContext);
            }
        }

        return calculationContexts;
    }

    /**
     * Check if a result was known before the next match: it is of an earlier round and, when the next match has already
     * been played (a round forecasted afterwards), it was played before that match. A postponed match of an earlier
     * round that was played after it does not count.
     */
    private static boolean isPlayedBefore(Result result, Result nextMatch, int roundToForecast) {
        return result.round() < roundToForecast
                && (!ForecastRoundSelector.hasStarted(nextMatch) || result.matchDate().isBefore(nextMatch.matchDate()));
    }

}
