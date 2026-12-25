package boets.be.nbts.forecasts.ingestion;

import boets.be.nbts.common.ApiQuotaExceededException;
import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.leagues.LeagueForecastApi;
import boets.be.nbts.leagues.domain.models.ForecastLeague;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.RoundStandings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.PayloadApplicationEvent;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DataIngestionServiceTest {

    private final LeagueForecastApi leagues = mock(LeagueForecastApi.class);
    private final ResultForecastApi results = mock(ResultForecastApi.class);
    private final ForecastService forecastService = mock(ForecastService.class);
    private final AtomicBoolean inTransaction = new AtomicBoolean();
    private final ConcurrentLinkedQueue<Boolean> publishedInTransaction = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<ForecastCollectedEvent> events = new ConcurrentLinkedQueue<>();
    private AnnotationConfigApplicationContext context;
    private DataIngestionService service;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigApplicationContext();
        context.registerBean(LeagueForecastApi.class, () -> leagues);
        context.registerBean(ResultForecastApi.class, () -> results);
        context.registerBean(ForecastService.class, () -> forecastService);
        context.registerBean(TransactionOperations.class, () -> transactionRecorder());
        context.registerBean("otherExecutor", Executor.class, () -> Runnable::run);
        context.register(ForecastIngestionExecutorConfiguration.class, DataIngestionService.class);
        context.addApplicationListener(event -> {
            if (event instanceof PayloadApplicationEvent<?> payloadEvent
                    && payloadEvent.getPayload() instanceof ForecastCollectedEvent collectedEvent) {
                events.add(collectedEvent);
                publishedInTransaction.add(inTransaction.get());
            }
        });
        context.refresh();
        service = context.getBean(DataIngestionService.class);
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @Test
    void ingestionUsesApplicationClassLoaderOnManagedWorkerAndPublishesCollectedData() {
        ForecastLeague league = new ForecastLeague(1, "League", 2026, "BE");
        Result currentRound = mock(Result.class);
        when(currentRound.round()).thenReturn(12);
        when(leagues.getSelectedLeaguesForForecasting()).thenReturn(List.of(league));
        ConcurrentLinkedQueue<ClassLoader> workerClassLoaders = new ConcurrentLinkedQueue<>();
        ConcurrentLinkedQueue<String> workerNames = new ConcurrentLinkedQueue<>();
        when(results.getResultsForForecasting(1, 2026)).thenAnswer(invocation -> {
            workerClassLoaders.add(Thread.currentThread().getContextClassLoader());
            workerNames.add(Thread.currentThread().getName());
            return List.of(currentRound);
        });
        when(results.getStandingsForForecasting(1, 2026, 12)).thenReturn(List.of());
        when(results.getCurrentRound(1, 2026)).thenReturn(Optional.of(currentRound));

        Thread submittingThread = Thread.currentThread();
        ClassLoader originalClassLoader = submittingThread.getContextClassLoader();
        try {
            submittingThread.setContextClassLoader(new ClassLoader(null) {});
            service.triggerDataIngestion();
        } finally {
            submittingThread.setContextClassLoader(originalClassLoader);
        }

        assertThat(workerNames).singleElement().asString().startsWith("forecast-ingestion-");
        assertThat(workerClassLoaders).containsExactly(ForecastIngestionExecutorConfiguration.class.getClassLoader());
        assertThat(events).containsExactly(new ForecastCollectedEvent(
                List.of(new ForecastRawData(league, List.of(currentRound), List.of(), 12))));
    }

    @Test
    void ingestionSkipsLeagueThatFailsAndPublishesTheOthers() {
        ForecastLeague failingLeague = new ForecastLeague(1, "Failing League", 2026, "BE");
        ForecastLeague league = new ForecastLeague(2, "League", 2026, "SE");
        when(leagues.getSelectedLeaguesForForecasting()).thenReturn(List.of(failingLeague, league));
        when(results.getResultsForForecasting(1, 2026))
                .thenThrow(new ApiQuotaExceededException(LocalDate.of(2026, 12, 6), 100));
        Result currentRound = mock(Result.class);
        when(currentRound.round()).thenReturn(12);
        when(results.getResultsForForecasting(2, 2026)).thenReturn(List.of(currentRound));
        when(results.getStandingsForForecasting(2, 2026, 12)).thenReturn(List.of());
        when(results.getCurrentRound(2, 2026)).thenReturn(Optional.of(currentRound));

        service.triggerDataIngestion();

        assertThat(events).containsExactly(new ForecastCollectedEvent(
                List.of(new ForecastRawData(league, List.of(currentRound), List.of(), 12))));
    }

    @Test
    void ingestionPublishesNothingWhenAllLeaguesFail() {
        when(leagues.getSelectedLeaguesForForecasting())
                .thenReturn(List.of(new ForecastLeague(1, "League", 2026, "BE")));
        when(results.getResultsForForecasting(1, 2026)).thenThrow(new IllegalStateException("API failed"));

        service.triggerDataIngestion();

        assertThat(events).isEmpty();
    }

    @Test
    void ingestionCollectsOutsideAndPublishesInsideATransaction() {
        ForecastLeague league = new ForecastLeague(1, "League", 2026, "BE");
        Result currentRound = mock(Result.class);
        when(currentRound.round()).thenReturn(12);
        when(leagues.getSelectedLeaguesForForecasting()).thenReturn(List.of(league));
        AtomicBoolean collectedInTransaction = new AtomicBoolean(true);
        when(results.getResultsForForecasting(1, 2026)).thenAnswer(invocation -> {
            collectedInTransaction.set(inTransaction.get());
            return List.of(currentRound);
        });
        when(results.getStandingsForForecasting(1, 2026, 12)).thenReturn(List.of());
        when(results.getCurrentRound(1, 2026)).thenReturn(Optional.of(currentRound));

        service.triggerDataIngestion();

        assertThat(collectedInTransaction).isFalse();
        assertThat(publishedInTransaction).containsExactly(true);
    }

    @Test
    void ingestionPublishesNothingForALeagueWhoseCurrentRoundIsAlreadyForecasted() {
        ForecastLeague forecasted = new ForecastLeague(1, "Forecasted League", 2026, "BE");
        ForecastLeague league = new ForecastLeague(2, "League", 2026, "SE");
        when(leagues.getSelectedLeaguesForForecasting()).thenReturn(List.of(forecasted, league));
        Result currentRound = mock(Result.class);
        when(currentRound.round()).thenReturn(12);
        for (int leagueId : new int[]{1, 2}) {
            when(results.getResultsForForecasting(leagueId, 2026)).thenReturn(List.of(currentRound));
            when(results.getStandingsForForecasting(leagueId, 2026, 12)).thenReturn(List.of());
            when(results.getCurrentRound(leagueId, 2026)).thenReturn(Optional.of(currentRound));
        }
        when(forecastService.isForecastAlreadyCalculated(forecasted, 12)).thenReturn(true);

        service.triggerDataIngestion();

        assertThat(events).containsExactly(new ForecastCollectedEvent(
                List.of(new ForecastRawData(league, List.of(currentRound), List.of(), 12))));
    }

    @Test
    void ingestionForecastsTheNextRoundWhenTheCurrentRoundHasBeenPlayed() {
        ForecastLeague league = new ForecastLeague(1, "League", 2026, "BE");
        Result played = new Result(1, "League", "A", "B", 1, 0, LocalDate.of(2026, 12, 13), "FT", true, false, 11, true);
        Result upcoming = new Result(2, "League", "B", "A", null, null, LocalDate.of(2026, 12, 19), "NS", false, false, 12, false);
        when(leagues.getSelectedLeaguesForForecasting()).thenReturn(List.of(league));
        when(results.getResultsForForecasting(1, 2026)).thenReturn(List.of(played, upcoming));
        when(results.getCurrentRound(1, 2026)).thenReturn(Optional.of(played));
        when(results.getStandingsForForecasting(1, 2026, 12)).thenReturn(List.of());
        List<RoundStandings> standingsPerRound = List.of(new RoundStandings(11, List.of()));
        when(results.findStoredStandingsPerRound(1, 2026)).thenReturn(standingsPerRound);

        service.triggerDataIngestion();

        assertThat(events).containsExactly(new ForecastCollectedEvent(
                List.of(new ForecastRawData(league, List.of(played, upcoming), standingsPerRound, 12))));
        verify(results, never()).getStandingsForForecasting(1, 2026, 11);
        // the standings for the round to forecast must be stored before all stored standings are read
        InOrder inOrder = inOrder(results);
        inOrder.verify(results).getStandingsForForecasting(1, 2026, 12);
        inOrder.verify(results).findStoredStandingsPerRound(1, 2026);
    }

    @Test
    void ingestionFetchesNoStandingsWhileTheCurrentRoundIsBeingPlayed() {
        ForecastLeague league = new ForecastLeague(1, "League", 2026, "BE");
        Result played = new Result(1, "League", "A", "B", 1, 0, LocalDate.of(2026, 12, 19), "FT", true, false, 11, true);
        Result notPlayed = new Result(2, "League", "C", "D", null, null, LocalDate.of(2026, 12, 20), "NS", false, false, 11, true);
        when(leagues.getSelectedLeaguesForForecasting()).thenReturn(List.of(league));
        when(results.getResultsForForecasting(1, 2026)).thenReturn(List.of(played, notPlayed));
        when(results.getCurrentRound(1, 2026)).thenReturn(Optional.of(played));

        service.triggerDataIngestion();

        assertThat(events).isEmpty();
        verify(results, never()).getStandingsForForecasting(anyInt(), anyInt(), anyInt());
    }

    /**
     * Runs the callback directly and records that a transaction is open while it runs.
     */
    private TransactionOperations transactionRecorder() {
        return new TransactionOperations() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                inTransaction.set(true);
                try {
                    return action.doInTransaction(new SimpleTransactionStatus());
                } finally {
                    inTransaction.set(false);
                }
            }
        };
    }
}
