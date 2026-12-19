package boets.be.nbts.forecasts.eventhandlers;

import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.forecasts.ingestion.ForecastCollectedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ForecastEventHandler {

    private final ForecastService forecastService;

    /**
     * Forecasts the current round of every league whose data was collected.
     */
    @ApplicationModuleListener
    public void onForecastDataCollected(ForecastCollectedEvent event) {
        event.forecastRawData().forEach(forecastService::forecastCurrentRound);
    }
}
