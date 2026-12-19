package boets.be.nbts.forecasts.eventhandlers;

import boets.be.nbts.forecasts.ingestion.ForecastCollectedEvent;
import boets.be.nbts.forecasts.ingestion.ForecastRawData;
import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.forecasts.domain.calculator.CalculationContext;
import boets.be.nbts.forecasts.domain.calculator.PointsCalculationEngine;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.results.domain.models.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class ForecastEventHandler {

    private final ForecastService forecastService;
    private final PointsCalculationEngine pointsCalculationEngine;


    @ApplicationModuleListener
    public void onForecastDataCollected(ForecastCollectedEvent event) {
        var rawDataList = event.forecastRawData();
        var updatedForecastList = new ArrayList<ForecastRawData>();

        //1. Verify if the forecast is still valid, if not, skip the forecasting for this league
        for (var rawData : rawDataList) {
            List<Result> results = rawData.results();
            //A. check if the current round is already forecasted, if so, skip the forecasting for this round and league
            if (forecastService.isForecastAlreadyCalculated(rawData)) {
                log.debug("[FORECASTS] Forecast already calculated for league {} and round {}, skipping forecasting", rawData.league().name(), rawData.currentRound());
                continue;
            }
            //B. check if the current round has already started, if so, skip the forecasting for this round and league
            if (forecastService.currentRoundAlreadyStarted(rawData)) {
                log.info("[FORECASTS] Current round {} of league {} has already started, skipping forecasting", rawData.currentRound(), rawData.league().name());
                continue;
            }
            //C. check if there are enough results to forecast, if not, skip the forecasting for this round and league
            if (!forecastService.canForecastResults(results)) {
                log.info("[FORECASTS] Not enough results to forecast for league {} and round {}, skipping forecasting", rawData.league().name(), rawData.currentRound());
                continue;
            }
            updatedForecastList.add(rawData);
        }

        // 2. For each valid raw data, prepare the data for forecasting, call the points engine rule and save the forecast results
        for (var rawData : updatedForecastList) {
            //A. Prepare the data for forecasting
           List<CalculationContext> calculationContexts = forecastService.prepareDataForForecasting(rawData);
           if (calculationContexts.isEmpty()) {
               log.info("[FORECASTS] No team of league {} has enough results and a match in round {}, skipping forecasting", rawData.league().name(), rawData.currentRound());
               continue;
           }
           List<Forecast> forecasts = new ArrayList<>();
           List<ForecastDetail> forecastDetails = new ArrayList<>();
           Forecast forecast = new Forecast(rawData.league().name(),
                   rawData.league().countryCode(),
                   calculationContexts.getFirst().nextMatch().round(),
                   forecastDetails);
           //B. Calculate all forecast details before matching opponents.
           List<ForecastForMatch> detailsByMatch = new ArrayList<>();
           for (var context : calculationContexts) {
               CalculationContext resultContext = pointsCalculationEngine.calculateTotalPoints(context);
               int totalOwnPoints = resultContext.teamScore() + resultContext.opponentRankScore();
               ForecastDetail detail = new ForecastDetail(resultContext.nextMatch().matchDate(), resultContext.nextMatch().homeTeam(),
                       resultContext.team(), resultContext.opponent(), resultContext.teamScore(), resultContext.opponentRankScore(),
                       totalOwnPoints, null, totalOwnPoints, resultContext.calculationHtml());
               detailsByMatch.add(new ForecastForMatch(resultContext.nextMatch().resultId(), detail));
           }
           for (var forecastForMatch : detailsByMatch) {
               ForecastDetail ownDetail = forecastForMatch.detail();
               Integer opponentPoints = detailsByMatch.stream()
                       .filter(candidate -> candidate.matchId() == forecastForMatch.matchId())
                       .map(ForecastForMatch::detail)
                       .filter(candidate -> candidate.team().equals(ownDetail.opponent())
                               && ownDetail.team().equals(candidate.opponent()))
                       .map(ForecastDetail::totalOwnPoints)
                       .findFirst().orElse(null);
               ForecastDetail detail = ownDetail;
               if (opponentPoints != null) {
                   detail = detail.withTotalOpponentPoints(opponentPoints);
                   String calculationHtml = detail.calculationHtml()
                           + "<h3>Eind score inclusief tegenstander</h3><p>"
                           + detail.totalOwnPoints() + " - (" + opponentPoints + ") = <b>"
                           + detail.totalPoints() + "</b></p>";
                   detail = detail.withCalculationHtml(calculationHtml);
               }
               forecastDetails.add(detail);
           }
           forecast = forecast.withForecastDetails(forecastDetails);
           forecasts.add(forecast);
           //C. save the forecast results
           ForecastRound forecastRound = new ForecastRound(calculationContexts.getFirst().nextMatch().round(), rawData.league().leagueId(), rawData.league().season());
           log.info("[FORECASTS] Forecast successful created for league and round : {}, {}", rawData.league().name(), rawData.currentRound());
           forecastService.saveForecast(forecastRound, forecasts);
        }

    }

    private record ForecastForMatch(int matchId, ForecastDetail detail) {}
}
