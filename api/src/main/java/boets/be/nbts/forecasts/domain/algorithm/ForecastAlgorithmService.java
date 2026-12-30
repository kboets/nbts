package boets.be.nbts.forecasts.domain.algorithm;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ForecastAlgorithmService {

    private final ForecastAlgorithmRepository forecastAlgorithmRepository;

    /**
     * Store the initial algorithm when it is missing. A stored one is never overwritten.
     * This runs before any other bean can use this service, so before the first forecast is calculated.
     */
    @PostConstruct
    void storeInitialAlgorithm() {
        if (!forecastAlgorithmRepository.existsById(ForecastAlgorithm.INITIAL)) {
            forecastAlgorithmRepository.save(ForecastAlgorithm.initial());
            log.info("[FORECASTS] Stored forecast algorithm {}", ForecastAlgorithm.INITIAL);
        }
    }

    /**
     * @param name - the name of a stored algorithm
     * @throws IllegalArgumentException when no algorithm is stored under the name
     */
    public ForecastAlgorithm getAlgorithm(String name) {
        return forecastAlgorithmRepository.findById(name)
                .orElseThrow(() -> new IllegalArgumentException("Unknown forecast algorithm: " + name));
    }
}
