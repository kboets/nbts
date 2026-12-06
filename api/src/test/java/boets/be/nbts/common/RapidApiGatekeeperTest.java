package boets.be.nbts.common;

import boets.be.nbts.admin.AdminService;
import boets.be.nbts.admin.domain.models.ApiCounter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class RapidApiGatekeeperTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 6);

    private final AdminService adminService = mock(AdminService.class);
    private TestGatekeeper gatekeeper;

    @BeforeEach
    void setUp() {
        when(adminService.getApiCounter(any(LocalDate.class))).thenReturn(new ApiCounter(0));
        gatekeeper = new TestGatekeeper(adminService, 100, Duration.ofSeconds(1), Duration.ofSeconds(10));
    }

    @Test
    void constructor_shouldNotLoadApiCounterImmediately() {
        reset(adminService);

        new TestGatekeeper(adminService, 100, Duration.ofSeconds(1), Duration.ofSeconds(10));

        verifyNoInteractions(adminService);
    }

    @Test
    void call_shouldCountAndPersistEveryCallInOneCounter() {
        gatekeeper.call(() -> "first");
        gatekeeper.call(() -> "second");

        assertThat(gatekeeper.getCallCount()).isEqualTo(2);
        verify(adminService).saveApiCounter(DAY, 1);
        verify(adminService).saveApiCounter(DAY, 2);
    }

    @Test
    void call_shouldContinueFromPersistedCounter() {
        when(adminService.getApiCounter(DAY)).thenReturn(new ApiCounter(40));

        gatekeeper.call(() -> "value");

        verify(adminService).saveApiCounter(DAY, 41);
    }

    @Test
    void call_shouldRefuseWithoutCallingTheApiWhenDailyLimitIsReached() {
        when(adminService.getApiCounter(DAY)).thenReturn(new ApiCounter(100));
        AtomicInteger apiCalls = new AtomicInteger();

        assertThatThrownBy(() -> gatekeeper.call(apiCalls::incrementAndGet))
                .isInstanceOf(ApiQuotaExceededException.class)
                .hasMessageContaining("100");
        assertThat(apiCalls).hasValue(0);
        verify(adminService, never()).saveApiCounter(any(), anyInt());
    }

    @Test
    void call_shouldWaitMinIntervalBetweenCalls() {
        gatekeeper.call(() -> "first");
        assertThat(gatekeeper.sleeps).isEmpty();

        gatekeeper.advance(Duration.ofMillis(300));
        gatekeeper.call(() -> "second");

        assertThat(gatekeeper.sleeps).containsExactly(Duration.ofMillis(700));
    }

    @Test
    void call_shouldNotWaitWhenMinIntervalHasPassed() {
        gatekeeper.call(() -> "first");
        gatekeeper.advance(Duration.ofSeconds(2));

        gatekeeper.call(() -> "second");

        assertThat(gatekeeper.sleeps).isEmpty();
    }

    @Test
    void call_shouldRetryOnceAfterTooManyRequestsWaitingAsAskedByTheApi() {
        Supplier<String> apiCall = failingTimes(1, retryAfter("5"));

        String result = gatekeeper.call(apiCall);

        assertThat(result).isEqualTo("value");
        assertThat(gatekeeper.sleeps).containsExactly(Duration.ofSeconds(5));
        assertThat(gatekeeper.getCallCount()).isEqualTo(2);
    }

    @Test
    void call_shouldThrowWhenRetryAlsoGetsTooManyRequests() {
        Supplier<String> apiCall = failingTimes(2, retryAfter("5"));

        assertThatThrownBy(() -> gatekeeper.call(apiCall))
                .isInstanceOf(HttpClientErrorException.TooManyRequests.class);
        assertThat(gatekeeper.getCallCount()).isEqualTo(2);
    }

    @Test
    void call_shouldNotRetryWhenDailyLimitIsReachedByTheFailedCall() {
        when(adminService.getApiCounter(DAY)).thenReturn(new ApiCounter(99));
        Supplier<String> apiCall = failingTimes(1, retryAfter("5"));

        assertThatThrownBy(() -> gatekeeper.call(apiCall)).isInstanceOf(ApiQuotaExceededException.class);
    }

    @Test
    void retryAfter_shouldUseHeaderCappedAtMaximumOrConfiguredWait() {
        assertThat(gatekeeper.retryAfter(retryAfter("3"))).isEqualTo(Duration.ofSeconds(3));
        assertThat(gatekeeper.retryAfter(retryAfter("3600"))).isEqualTo(RapidApiGatekeeper.MAX_RETRY_WAIT);
        assertThat(gatekeeper.retryAfter(retryAfter("Wed, 21 Oct 2026 07:28:00 GMT"))).isEqualTo(Duration.ofSeconds(10));
        assertThat(gatekeeper.retryAfter(new HttpHeaders())).isEqualTo(Duration.ofSeconds(10));
        assertThat(gatekeeper.retryAfter(null)).isEqualTo(Duration.ofSeconds(10));
    }

    @Test
    void getCallCount_shouldReloadCounterWhenDayChanges() {
        when(adminService.getApiCounter(DAY)).thenReturn(new ApiCounter(4));

        assertThat(gatekeeper.getCallCount()).isEqualTo(4);

        gatekeeper.today = DAY.plusDays(1);

        assertThat(gatekeeper.getCallCount()).isZero();
        verify(adminService).getApiCounter(DAY);
        verify(adminService).getApiCounter(DAY.plusDays(1));
    }

    @Test
    void saveApiCounter_shouldPersistCounterForLoadedDate() {
        when(adminService.getApiCounter(DAY)).thenReturn(new ApiCounter(3));
        assertThat(gatekeeper.getCallCount()).isEqualTo(3);

        gatekeeper.today = DAY.plusDays(1);
        gatekeeper.saveApiCounter();

        verify(adminService).saveApiCounter(DAY, 3);
        verify(adminService, never()).saveApiCounter(DAY.plusDays(1), 3);
    }

    @Test
    void call_shouldLetOnlyOneCallThroughAtATime() {
        RapidApiGatekeeper realGatekeeper = new RapidApiGatekeeper(adminService, 100, Duration.ZERO, Duration.ZERO);
        AtomicInteger active = new AtomicInteger();
        AtomicInteger maxActive = new AtomicInteger();
        Supplier<String> slowCall = () -> {
            maxActive.accumulateAndGet(active.incrementAndGet(), Math::max);
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            active.decrementAndGet();
            return "value";
        };

        CompletableFuture.allOf(
                CompletableFuture.runAsync(() -> realGatekeeper.call(slowCall)),
                CompletableFuture.runAsync(() -> realGatekeeper.call(slowCall)),
                CompletableFuture.runAsync(() -> realGatekeeper.call(slowCall))).join();

        assertThat(maxActive).hasValue(1);
        assertThat(realGatekeeper.getCallCount()).isEqualTo(3);
    }

    private static HttpHeaders retryAfter(String value) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, value);
        return headers;
    }

    private static Supplier<String> failingTimes(int failures, HttpHeaders headers) {
        AtomicInteger attempts = new AtomicInteger();
        return () -> {
            if (attempts.incrementAndGet() <= failures) {
                throw HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", headers, null, null);
            }
            return "value";
        };
    }

    /**
     * Gatekeeper on a fake clock: waits are recorded and advance the clock instead of sleeping.
     */
    private static final class TestGatekeeper extends RapidApiGatekeeper {

        private final List<Duration> sleeps = new ArrayList<>();
        private LocalDate today = DAY;
        private long nanos;

        private TestGatekeeper(AdminService adminService, int dailyLimit, Duration minInterval, Duration retryWait) {
            super(adminService, dailyLimit, minInterval, retryWait);
        }

        @Override
        protected LocalDate currentDate() {
            return today;
        }

        @Override
        protected long nanoTime() {
            return nanos;
        }

        @Override
        protected void sleep(Duration duration) {
            sleeps.add(duration);
            advance(duration);
        }

        private void advance(Duration duration) {
            nanos += duration.toNanos();
        }
    }
}
