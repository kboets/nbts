package boets.be.nbts.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

@Configuration
@EnableCaching
public class NbtsCacheConfiguration {

    /**
     * Caches emptied explicitly with {@code @CacheEvict} when their data changes: no expiry.
     */
    static final List<String> EVICTED_CACHES = List.of("leagues", "selectedLeagues");

    /**
     * Caches in front of data persisted in MongoDB that is refreshed from the API: they expire, so the
     * persisted data (and its refresh rules) is consulted again.
     */
    static final List<String> EXPIRING_CACHES = List.of("results", "standings");

    @Bean
    public CacheManager cacheManager(@Value("${nbts.cache.results-ttl:10m}") String resultsTtl) {
        return createCacheManager(DurationStyle.detectAndParse(resultsTtl), Ticker.systemTicker());
    }

    static CaffeineCacheManager createCacheManager(Duration expiringCachesTtl, Ticker ticker) {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        // only the caches registered below exist, as with the former ConcurrentMapCacheManager
        cacheManager.setCacheNames(List.of());
        EVICTED_CACHES.forEach(name ->
                cacheManager.registerCustomCache(name, Caffeine.newBuilder().ticker(ticker).build()));
        EXPIRING_CACHES.forEach(name ->
                cacheManager.registerCustomCache(name, Caffeine.newBuilder()
                        .ticker(ticker)
                        .expireAfterWrite(expiringCachesTtl)
                        .build()));
        return cacheManager;
    }
}
