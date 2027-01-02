package boets.be.nbts.forecasts.domain.algorithm;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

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
     * All stored algorithms, ordered by name. They are read again on every call, so a new or changed algorithm is used
     * without a restart.
     */
    public List<ForecastAlgorithm> getAlgorithms() {
        return forecastAlgorithmRepository.findAll(Sort.by("name"));
    }

    /**
     * The stored algorithm with the given name, or empty when there is none.
     */
    public Optional<ForecastAlgorithm> getAlgorithm(String name) {
        return forecastAlgorithmRepository.findById(name);
    }
}
