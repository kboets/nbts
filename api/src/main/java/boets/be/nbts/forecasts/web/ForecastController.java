package boets.be.nbts.forecasts.web;

import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithmDeletionService;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithmService;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.ingestion.MissingForecastService;
import boets.be.nbts.forecasts.ingestion.MissingForecasts;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The stored forecasts. The optional {@code algorithm} selects the algorithm they are calculated with,
 * see {@link ForecastAlgorithmService#nameOrDefault}.
 */
@RestController
@RequestMapping("/api")
@AllArgsConstructor
@Slf4j
public class ForecastController {

    private final ForecastService forecastService;
    private final MissingForecastService missingForecastService;
    private final ForecastAlgorithmService forecastAlgorithmService;
    private final ForecastAlgorithmDeletionService forecastAlgorithmDeletionService;

    /**
     * The names of all stored algorithms, ordered by name: the values the parameter {@code algorithm} can have.
     */
    @GetMapping("/forecasts/algorithms")
    public ResponseEntity<List<String>> getAlgorithms() {
        return ResponseEntity.ok(forecastAlgorithmService.getAlgorithms().stream().map(ForecastAlgorithm::name).toList());
    }

    /**
     * The points of one algorithm; not found when no algorithm has that name.
     */
    @GetMapping("/forecasts/algorithms/{name}")
    public ResponseEntity<ForecastAlgorithm> getAlgorithm(@PathVariable String name) {
        return ResponseEntity.of(forecastAlgorithmService.getAlgorithm(name));
    }

    /**
     * Add an algorithm; a bad request when its name or some of its points are missing or not allowed, a conflict when
     * there is already one with that name.
     */
    @PostMapping("/forecasts/algorithms")
    public ResponseEntity<ForecastAlgorithm> addAlgorithm(@RequestBody NewAlgorithmRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(forecastAlgorithmService.addAlgorithm(request.toAlgorithm()));
    }

    /**
     * Delete an algorithm with all its forecasts and reviews; not found when no algorithm has that name, a conflict
     * when it is the only one.
     */
    @DeleteMapping("/forecasts/algorithms/{name}")
    public ResponseEntity<Void> deleteAlgorithm(@PathVariable String name) {
        return forecastAlgorithmDeletionService.deleteAlgorithm(name)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @GetMapping("/forecasts/{leagueId}/{round}/{season}")
    public ResponseEntity<List<Forecast>> getForecasts(@PathVariable int leagueId, @PathVariable int round, @PathVariable int season,
                                                       @RequestParam(required = false) String algorithm) {
        log.debug("Getting forecasts for leagueId: {}, round: {}, season: {}", leagueId, round, season);
        List<Forecast> forecasts = forecastService.getForecasts(forecastAlgorithmService.nameOrDefault(algorithm), leagueId, round, season);
        return ResponseEntity.ok(forecasts);
    }

    /**
     * All forecasts with more than 100 total points, ordered by total points descending (highest first).
     * Each returned forecast contains exactly one forecast detail.
     */
    @GetMapping("/forecasts/top")
    public ResponseEntity<PagedModel<Forecast>> getTopForecasts(@RequestParam(defaultValue = "0") int page,
                                                                @RequestParam(defaultValue = "20") int size,
                                                                @RequestParam(required = false) String algorithm) {
        log.debug("Getting top forecasts, page: {}, size: {}", page, size);
        return ResponseEntity.ok(new PagedModel<>(forecastService.getTopForecasts(forecastAlgorithmService.nameOrDefault(algorithm), pageRequest(page, size))));
    }

    /**
     * The forecast with the highest total points of every round, ordered by total points descending.
     * Each returned forecast contains exactly one forecast detail.
     */
    @GetMapping("/forecasts/top-per-round")
    public ResponseEntity<PagedModel<Forecast>> getHighestForecastPerRound(@RequestParam(defaultValue = "0") int page,
                                                                           @RequestParam(defaultValue = "20") int size,
                                                                           @RequestParam(required = false) String algorithm) {
        log.debug("Getting highest forecast per round, page: {}, size: {}", page, size);
        return ResponseEntity.ok(new PagedModel<>(forecastService.getHighestForecastPerRound(forecastAlgorithmService.nameOrDefault(algorithm), pageRequest(page, size))));
    }

    /**
     * All forecasts of the next round of every league, ordered by total points descending (highest first).
     * Each returned forecast contains exactly one forecast detail.
     * The optional {@code minPoints} keeps only forecasts with at least that many total points.
     */
    @GetMapping("/forecasts/next")
    public ResponseEntity<PagedModel<Forecast>> getNextRoundForecasts(@RequestParam(defaultValue = "0") int page,
                                                                      @RequestParam(defaultValue = "20") int size,
                                                                      @RequestParam(required = false) Integer minPoints,
                                                                      @RequestParam(required = false) String algorithm) {
        log.debug("Getting next round forecasts, page: {}, size: {}, minPoints: {}", page, size, minPoints);
        return ResponseEntity.ok(new PagedModel<>(
                forecastService.getNextRoundForecasts(forecastAlgorithmService.nameOrDefault(algorithm), minPoints, pageRequest(page, size))));
    }

    /**
     * Calculate the forecasts of past rounds that were never forecasted, for all selected leagues. Only runs when
     * called; forecasts that are already stored are not changed.
     */
    @PostMapping("/forecasts/missing")
    public ResponseEntity<List<MissingForecasts>> calculateMissingForecasts() {
        return ResponseEntity.ok(missingForecastService.calculateMissingForecasts());
    }

    private static PageRequest pageRequest(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100));
    }
}
