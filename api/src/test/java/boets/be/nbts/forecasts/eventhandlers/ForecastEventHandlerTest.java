package boets.be.nbts.forecasts.eventhandlers;

import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.forecasts.ingestion.ForecastCollectedEvent;
import boets.be.nbts.forecasts.ingestion.ForecastRawData;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;

import static org.mockito.Mockito.*;

class ForecastEventHandlerTest {

    @Test
    void forecastsTheCurrentRoundOfEveryCollectedLeague() {
        ForecastService service = mock(ForecastService.class);
        ForecastRawData first = new ForecastRawData(new ForecastLeague(1, "League", 2026, "BE"), List.of(), List.of(), 8);
        ForecastRawData second = new ForecastRawData(new ForecastLeague(2, "Other", 2026, "NL"), List.of(), List.of(), 8);

        new ForecastEventHandler(service).onForecastDataCollected(new ForecastCollectedEvent(List.of(first, second)));

        InOrder inOrder = inOrder(service);
        inOrder.verify(service).forecastCurrentRound(first);
        inOrder.verify(service).forecastCurrentRound(second);
        verifyNoMoreInteractions(service);
    }
}
