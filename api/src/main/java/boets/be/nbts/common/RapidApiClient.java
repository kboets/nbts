package boets.be.nbts.common;

import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;

import java.util.Map;

/**
 * Base class of the clients of the football API. Every call goes through the shared {@link RapidApiGatekeeper},
 * which counts the calls, enforces the daily budget and spaces the calls.
 */
public abstract class RapidApiClient {

    private final RestClient restClient;
    private final RapidApiGatekeeper gatekeeper;

    protected RapidApiClient(RestClient.Builder restClientBuilder, String apiKey, RapidApiGatekeeper gatekeeper) {
        String baseUrl = "https://api-football-v1.p.rapidapi.com/";
        this.restClient = restClientBuilder.baseUrl(baseUrl)
                .defaultHeader("x-rapidapi-value", "api-football-v1.p.rapidapi.com")
                .defaultHeader("x-rapidapi-key", apiKey)
                .build();
        this.gatekeeper = gatekeeper;
    }

    protected <T> T get(String path, Class<T> responseType) {
        return get(path, responseType, Map.of());
    }

    protected <T> T get(String path, Class<T> responseType, Map<String, ?> queryParams) {
        return gatekeeper.call(() -> restClient.get()
                .uri(uriBuilder -> {
                    UriBuilder builder = uriBuilder.path(path);

                    queryParams.forEach(builder::queryParam);

                    return builder.build();
                })
                .retrieve()
                .body(responseType));
    }

    /**
     * Number of calls made today, by all clients together.
     */
    public int getCallCount() {
        return gatekeeper.getCallCount();
    }
}
