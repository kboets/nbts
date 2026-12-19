package boets.be.nbts.forecasts.ingestion;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.events.AbandonPolicy;
import org.springframework.modulith.events.AbandonedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Cleans up the event publications of forecast data that could not be handled.
 * Such a publication is never resubmitted: the next data ingestion run collects the data again and forecasts the
 * league anyway. Failed publications are abandoned right away and deleted once they are older than
 * {@link #KEEP_ABANDONED}, so they can still be inspected for a while.
 */
@Slf4j
@Component
class ForecastEventPublicationCleanup {

    static final Duration KEEP_ABANDONED = Duration.ofDays(7);

    private final FailedEventPublications failedEventPublications;
    private final AbandonedEventPublications abandonedEventPublications;
    private final Clock clock;

    @Autowired
    ForecastEventPublicationCleanup(FailedEventPublications failedEventPublications,
                                    AbandonedEventPublications abandonedEventPublications) {
        this(failedEventPublications, abandonedEventPublications, Clock.systemUTC());
    }

    ForecastEventPublicationCleanup(FailedEventPublications failedEventPublications,
                                    AbandonedEventPublications abandonedEventPublications, Clock clock) {
        this.failedEventPublications = failedEventPublications;
        this.abandonedEventPublications = abandonedEventPublications;
        this.clock = clock;
    }

    /**
     * Runs shortly after the application has started, and then daily while it runs: the application does not run
     * all the time (it runs locally, when needed), so a fixed time of day would mostly be missed.
     */
    @Scheduled(initialDelayString = "${nbts.forecasts.event-cleanup.initial-delay:5m}",
            fixedDelayString = "${nbts.forecasts.event-cleanup.interval:1d}")
    void cleanUpFailedForecastPublications() {
        failedEventPublications.applyAbandonPolicy(publication -> isForecastData(publication)
                ? AbandonPolicy.Decision.ABANDON
                : AbandonPolicy.Decision.DEFAULT);

        Instant deleteBefore = clock.instant().minus(KEEP_ABANDONED);
        abandonedEventPublications.deletePublications(publication -> isForecastData(publication)
                && publication.getPublicationDate().isBefore(deleteBefore));
        log.info("[FORECASTS] Cleaned up failed forecast event publications");
    }

    private static boolean isForecastData(EventPublication publication) {
        return publication.getEvent() instanceof ForecastCollectedEvent;
    }
}
