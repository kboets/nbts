package boets.be.nbts.forecasts.ingestion;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.modulith.events.AbandonPolicy;
import org.springframework.modulith.events.AbandonedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ForecastEventPublicationCleanupTest {

    private static final Instant NOW = Instant.parse("2026-12-19T04:00:00Z");

    private final FailedEventPublications failed = mock(FailedEventPublications.class);
    private final AbandonedEventPublications abandoned = mock(AbandonedEventPublications.class);
    private final ForecastEventPublicationCleanup cleanup =
            new ForecastEventPublicationCleanup(failed, abandoned, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void abandonsOnlyFailedForecastPublications() {
        cleanup.cleanUpFailedForecastPublications();

        ArgumentCaptor<AbandonPolicy> policy = ArgumentCaptor.forClass(AbandonPolicy.class);
        verify(failed).applyAbandonPolicy(policy.capture());
        assertThat(policy.getValue().shouldAbandon(publication(forecastEvent(), NOW)))
                .isEqualTo(AbandonPolicy.Decision.ABANDON);
        assertThat(policy.getValue().shouldAbandon(publication("other event", NOW)))
                .isEqualTo(AbandonPolicy.Decision.DEFAULT);
    }

    @Test
    void deletesOnlyAbandonedForecastPublicationsOlderThanAWeek() {
        cleanup.cleanUpFailedForecastPublications();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Predicate<EventPublication>> filter = ArgumentCaptor.forClass(Predicate.class);
        verify(abandoned).deletePublications(filter.capture());
        Instant weekAgo = NOW.minus(ForecastEventPublicationCleanup.KEEP_ABANDONED);
        assertThat(filter.getValue().test(publication(forecastEvent(), weekAgo.minus(Duration.ofMinutes(1))))).isTrue();
        assertThat(filter.getValue().test(publication(forecastEvent(), weekAgo.plus(Duration.ofMinutes(1))))).isFalse();
        assertThat(filter.getValue().test(publication("other event", weekAgo.minus(Duration.ofDays(1))))).isFalse();
    }

    private static ForecastCollectedEvent forecastEvent() {
        return new ForecastCollectedEvent(List.of());
    }

    private static EventPublication publication(Object event, Instant publicationDate) {
        EventPublication publication = mock(EventPublication.class);
        lenient().when(publication.getEvent()).thenReturn(event);
        lenient().when(publication.getPublicationDate()).thenReturn(publicationDate);
        return publication;
    }

    @Test
    void runsFiveMinutesAfterStartupAndThenDailyByDefault() throws NoSuchMethodException {
        Scheduled scheduled = ForecastEventPublicationCleanup.class
                .getDeclaredMethod("cleanUpFailedForecastPublications").getAnnotation(Scheduled.class);

        assertThat(scheduled.cron()).isEmpty();
        assertThat(scheduled.initialDelayString()).isEqualTo("${nbts.forecasts.event-cleanup.initial-delay:5m}");
        assertThat(scheduled.fixedDelayString()).isEqualTo("${nbts.forecasts.event-cleanup.interval:1d}");
    }
}
