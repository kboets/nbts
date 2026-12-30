package boets.be.nbts.forecasts.ingestion;

import boets.be.nbts.forecasts.domain.ForecastRoundSelector;
import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.leagues.LeagueForecastApi;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Calculates the forecasts of past rounds that were never forecasted with one or more algorithms, e.g. because the
 * application was not running before the round started, or because the algorithm was added later.
 * Not scheduled: it only runs when it is triggered manually.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MissingForecastService {

    private final LeagueForecastApi leagueForecastApi;
    private final ResultForecastApi resultForecastApi;
    private final ForecastService forecastService;

    /**
     * Calculate and store the missing forecast of every past round (see {@link ForecastRoundSelector#findPastRounds})
     * of the selected leagues, in their current season. Stored forecasts are left alone, so it can safely be repeated.
     * A league that fails (e.g. API limit reached) does not hold back the others.
     * @return the outcome for every selected league
     */
    public List<MissingForecasts> calculateMissingForecasts() {
        log.info("[FORECASTS] Calculating the missing forecasts of past rounds");
        return leagueForecastApi.getSelectedLeaguesForForecasting().stream()
                .map(this::calculateMissingForecasts)
                .toList();
    }

    private MissingForecasts calculateMissingForecasts(ForecastLeague league) {
        List<Integer> calculated = new ArrayList<>();
        List<Integer> skipped = new ArrayList<>();
        String error = null;
        try {
            calculateMissingForecasts(league, calculated, skipped);
        } catch (RuntimeException e) {
            log.warn("[FORECASTS] Calculating the missing forecasts of league {} ({}) failed", league.name(), league.leagueId(), e);
            error = e.getMessage() != null ? e.getMessage() : e.toString();
        }
        log.info("[FORECASTS] Missing forecasts of league {}: calculated rounds {}, skipped rounds {}", league.name(), calculated, skipped);
        return new MissingForecasts(league.leagueId(), league.name(), league.season(), calculated, skipped, error);
    }

    private void calculateMissingForecasts(ForecastLeague league, List<Integer> calculated, List<Integer> skipped) {
        var results = resultForecastApi.getResultsForForecasting(league.leagueId(), league.season());
        int currentRound = resultForecastApi.getCurrentRound(league.leagueId(), league.season())
                .map(Result::round).orElse(0);
        List<Integer> missingRounds = ForecastRoundSelector.findPastRounds(results, currentRound).stream()
                .filter(round -> !forecastService.isForecastAlreadyCalculated(league, round))
                .toList();
        if (missingRounds.isEmpty()) {
            return;
        }
        // only the stored standings: fetching them now would store today's standings for a past round
        var standingsPerRound = resultForecastApi.findStoredStandingsPerRound(league.leagueId(), league.season());
        if (standingsPerRound.isEmpty()) {
            throw new IllegalStateException("No standings stored, the opponents cannot be ranked");
        }
        for (int round : missingRounds) {
            var rawData = new ForecastRawData(league, results, standingsPerRound, round);
            boolean created = forecastService.canForecastRound(rawData)
                    && !forecastService.createForecasts(rawData).isEmpty();
            (created ? calculated : skipped).add(round);
        }
    }
}
