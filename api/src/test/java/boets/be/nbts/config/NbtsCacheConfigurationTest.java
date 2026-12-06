package boets.be.nbts.config;

import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.caffeine.CaffeineCacheManager;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class NbtsCacheConfigurationTest {

    private final AtomicLong nanos = new AtomicLong();
    private final CaffeineCacheManager cacheManager =
            NbtsCacheConfiguration.createCacheManager(Duration.ofMinutes(10), nanos::get);

    @Test
    void resultsAndStandingsExpireAfterTtl() {
        for (String name : NbtsCacheConfiguration.EXPIRING_CACHES) {
            Cache cache = cacheManager.getCache(name);
            cache.put("113:2026", "value");

            advance(Duration.ofMinutes(10).minusNanos(1));
            assertThat(cache.get("113:2026")).as(name + " before ttl").isNotNull();

            advance(Duration.ofNanos(1));
            assertThat(cache.get("113:2026")).as(name + " after ttl").isNull();
        }
    }

    @Test
    void leagueCachesDoNotExpire() {
        for (String name : NbtsCacheConfiguration.EVICTED_CACHES) {
            Cache cache = cacheManager.getCache(name);
            cache.put("BE", "value");

            advance(Duration.ofDays(30));

            assertThat(cache.get("BE")).as(name).isNotNull();
        }
    }

    @Test
    void onlyConfiguredCachesExist() {
        assertThat(cacheManager.getCacheNames())
                .containsExactlyInAnyOrder("leagues", "selectedLeagues", "results", "standings");
        assertThat(cacheManager.getCache("unknown")).isNull();
    }

    private void advance(Duration duration) {
        nanos.addAndGet(duration.toNanos());
    }
}
