package boets.be.nbts.common;

import boets.be.nbts.admin.AdminService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.http.HttpHeaders;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

import java.time.Duration;
import java.time.LocalDate;
import java.util.function.Supplier;

/**
 * The single way to the football API, shared by all {@link RapidApiClient}s:
 * <ul>
 *     <li>one daily call counter, persisted through the {@link AdminService};</li>
 *     <li>a daily budget: when it is used up, calls are refused with an {@link ApiQuotaExceededException};</li>
 *     <li>one call at a time, with a minimum interval between calls, so no bursts reach the API;</li>
 *     <li>one retry after a "429 Too Many Requests", after waiting as asked by the API.</li>
 * </ul>
 */
@Slf4j
@Component
public class RapidApiGatekeeper {

    /**
     * Longest wait honoured from a Retry-After header.
     */
    static final Duration MAX_RETRY_WAIT = Duration.ofSeconds(60);

    private final AdminService adminService;
    private final int dailyLimit;
    private final Duration minInterval;
    private final Duration retryWait;

    private LocalDate counterDate;
    private int counter;
    private long lastCallNanos;
    private boolean callMade;

    @Autowired
    public RapidApiGatekeeper(AdminService adminService,
                              @Value("${nbts.rapidApi.daily-limit:100}") int dailyLimit,
                              @Value("${nbts.rapidApi.min-interval:1s}") String minInterval,
                              @Value("${nbts.rapidApi.retry-wait:10s}") String retryWait) {
        this(adminService, dailyLimit, DurationStyle.detectAndParse(minInterval), DurationStyle.detectAndParse(retryWait));
    }

    RapidApiGatekeeper(AdminService adminService, int dailyLimit, Duration minInterval, Duration retryWait) {
        this.adminService = adminService;
        this.dailyLimit = dailyLimit;
        this.minInterval = minInterval;
        this.retryWait = retryWait;
    }

    /**
     * Makes the call when the daily budget allows it, after the minimum interval since the previous call.
     * A "429 Too Many Requests" is retried once; a second one is thrown.
     *
     * @throws ApiQuotaExceededException when the daily budget is used up
     */
    public synchronized <T> T call(Supplier<T> apiCall) {
        try {
            return callOnce(apiCall);
        } catch (HttpClientErrorException.TooManyRequests e) {
            Duration wait = retryAfter(e.getResponseHeaders());
            log.warn("Football API answered 429 Too Many Requests, retrying once in {}", wait);
            sleep(wait);
            return callOnce(apiCall);
        }
    }

    public synchronized int getCallCount() {
        ensureCounterLoadedFor(currentDate());
        return counter;
    }

    @Scheduled(cron = "0 0 0 * * *")
    public synchronized void resetCounter() {
        ensureCounterLoadedFor(currentDate());
    }

    @PreDestroy
    public synchronized void saveApiCounter() {
        if (counterDate == null) {
            return;
        }
        adminService.saveApiCounter(counterDate, counter);
    }

    private <T> T callOnce(Supplier<T> apiCall) {
        LocalDate today = currentDate();
        ensureCounterLoadedFor(today);
        if (counter >= dailyLimit) {
            throw new ApiQuotaExceededException(today, dailyLimit);
        }
        waitForMinInterval();
        // counted before the call: a call that fails may still count for the provider
        counter++;
        adminService.saveApiCounter(today, counter);
        try {
            return apiCall.get();
        } finally {
            lastCallNanos = nanoTime();
            callMade = true;
        }
    }

    private void waitForMinInterval() {
        if (!callMade) {
            return;
        }
        long remainingNanos = minInterval.toNanos() - (nanoTime() - lastCallNanos);
        if (remainingNanos > 0) {
            sleep(Duration.ofNanos(remainingNanos));
        }
    }

    /**
     * The wait asked for in the Retry-After header (in seconds), capped at {@link #MAX_RETRY_WAIT};
     * the configured retry wait when the header is missing or not a number of seconds.
     */
    Duration retryAfter(HttpHeaders headers) {
        String value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (value != null) {
            try {
                Duration requested = Duration.ofSeconds(Long.parseLong(value.trim()));
                return requested.compareTo(MAX_RETRY_WAIT) > 0 ? MAX_RETRY_WAIT : requested;
            } catch (NumberFormatException e) {
                log.debug("Retry-After header '{}' is not a number of seconds", value);
            }
        }
        return retryWait;
    }

    private void ensureCounterLoadedFor(LocalDate date) {
        if (date.equals(counterDate)) {
            return;
        }
        log.info("Synchronizing API counter for {}", date);
        counter = adminService.getApiCounter(date).counter();
        counterDate = date;
    }

    protected LocalDate currentDate() {
        return LocalDate.now();
    }

    protected long nanoTime() {
        return System.nanoTime();
    }

    protected void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to call the football API", e);
        }
    }
}
