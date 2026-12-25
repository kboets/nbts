package boets.be.nbts.forecasts.ingestion;

import boets.be.nbts.forecasts.domain.ForecastRoundSelector;
import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.leagues.LeagueForecastApi;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

@Slf4j
@Service
public class DataIngestionService {

    private final LeagueForecastApi leagueForecastApi;
    private final ResultForecastApi resultForecastApi;
    private final ForecastService forecastService;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactionOperations;
    private final Executor forecastIngestionExecutor;

    public DataIngestionService(LeagueForecastApi leagueForecastApi, ResultForecastApi resultForecastApi,
                                ForecastService forecastService, ApplicationEventPublisher eventPublisher,
                                TransactionOperations transactionOperations,
                                @Qualifier("forecastIngestionExecutor") Executor forecastIngestionExecutor) {
        this.leagueForecastApi = leagueForecastApi;
        this.resultForecastApi = resultForecastApi;
        this.forecastService = forecastService;
        this.eventPublisher = eventPublisher;
        this.transactionOperations = transactionOperations;
        this.forecastIngestionExecutor = forecastIngestionExecutor;
    }

    /**
     * This method is scheduled to run every 10 minutes and triggers the data ingestion process for forecasting.
     * It performs the following steps:
     * 1. Retrieves all the selected leagues for which the forecasts should be calculated.
     * 2. For each league, in parallel using CompletableFuture: retrieves the results, selects the round to forecast
     * (see {@link ForecastRoundSelector}) and, when that round is not forecasted yet, retrieves the standings.
     * 3. Waits for all external calls to finish.
     * 4. Publishes an event with the collected forecast data of every league with a round to forecast.
     * No transaction is open while the data is collected: only the publishing runs in a (short) transaction, which
     * {@code @ApplicationModuleListener} needs to receive the events, after the commit.
     */
    @Scheduled(cron = "0 */10 * ? * *")
    public void triggerDataIngestion() {
        log.info("[FORECASTS] Triggering data ingestion");
        //1. get the leagues for which the forecasts should be calculated
        var selectedLeagues = leagueForecastApi.getSelectedLeaguesForForecasting();
        log.info("[FORECASTS] Number of selected leagues to forecast: {}", selectedLeagues.size());
        //2. For each league, collect the data of the round to forecast in parallel using CompletableFuture
        var futures = selectedLeagues.stream()
                .map(league -> CompletableFuture.supplyAsync(() -> collectRoundToForecast(league), forecastIngestionExecutor)
                        // a league whose data could not be collected (e.g. API limit reached) is skipped in this run;
                        // the other leagues are still forecasted and the next run tries the league again
                        .exceptionally(failure -> {
                            Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                                    ? failure.getCause() : failure;
                            log.warn("[FORECASTS] Skipping league {} ({}) in this run: {}",
                                    league.name(), league.leagueId(), cause.toString());
                            return null;
                        })
                ).toList();

        //3. Wait for all external calls to finish
        log.info("[FORECASTS] Waiting for all external calls to finish");
        var rawDataList = futures.stream()
                .map(CompletableFuture::join)
                .filter(Objects::nonNull)
                .toList();

        //4. Publish an event for every league with a round to forecast
        if (rawDataList.isEmpty()) {
            log.info("[FORECASTS] No league needs a new forecast");
            return;
        }
        log.info("[FORECASTS] ************** Publishing ForecastCollectedEvent with {} raw data entries ***********************", rawDataList.size());
        transactionOperations.executeWithoutResult(status -> rawDataList.forEach(rawData ->
                eventPublisher.publishEvent(new ForecastCollectedEvent(List.of(rawData)))
        ));
    }

    /**
     * Collect the data to forecast the next round of a league that is not forecasted yet.
     * @return the collected data, or null when the league has no round to forecast now or it is already forecasted
     */
    private ForecastRawData collectRoundToForecast(ForecastLeague league) {
        var results = resultForecastApi.getResultsForForecasting(league.leagueId(), league.season());
        int currentRound = resultForecastApi.getCurrentRound(league.leagueId(), league.season())
                .map(Result::round).orElse(0);
        OptionalInt roundToForecast = ForecastRoundSelector.findRoundToForecast(results, currentRound);
        if (roundToForecast.isEmpty()) {
            log.debug("[FORECASTS] No round to forecast for league {} (current round {})", league.name(), currentRound);
            return null;
        }
        int round = roundToForecast.getAsInt();
        if (forecastService.isForecastAlreadyCalculated(league, round)) {
            log.debug("[FORECASTS] Forecast already calculated for league {} and round {}, nothing to publish", league.name(), round);
            return null;
        }
        // makes sure the standings for the round to forecast are stored: they are fetched again once the previous round
        // has been played. They are read below, together with the standings of the earlier rounds
        resultForecastApi.getStandingsForForecasting(league.leagueId(), league.season(), round);
        // all stored standings, to rank the opponents at the time of the previous matches
        var standingsPerRound = resultForecastApi.findStoredStandingsPerRound(league.leagueId(), league.season());
        return new ForecastRawData(league, results, standingsPerRound, round);
    }
}
