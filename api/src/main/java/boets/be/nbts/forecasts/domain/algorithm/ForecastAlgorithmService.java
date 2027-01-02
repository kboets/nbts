package boets.be.nbts.forecasts.domain.algorithm;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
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
     * Store the initial algorithm when there is no algorithm at all. A stored one is never overwritten, and a deleted
     * one does not come back as long as there is another algorithm.
     * This runs before any other bean can use this service, so before the first forecast is calculated.
     */
    @PostConstruct
    void storeInitialAlgorithm() {
        if (forecastAlgorithmRepository.count() == 0) {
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

    /**
     * Store a new algorithm. It is used from the next calculated forecast on.
     * @throws AlgorithmExistsException when there is an algorithm with that name, in upper or lower case
     */
    public ForecastAlgorithm addAlgorithm(ForecastAlgorithm algorithm) {
        if (getAlgorithms().stream().anyMatch(stored -> stored.name().equalsIgnoreCase(algorithm.name()))) {
            throw new AlgorithmExistsException(algorithm.name());
        }
        try {
            // insert never overwrites, also not an algorithm that was added in the meantime
            ForecastAlgorithm added = forecastAlgorithmRepository.insert(algorithm);
            log.info("[FORECASTS] Added forecast algorithm {}", added.name());
            return added;
        } catch (DuplicateKeyException e) {
            throw new AlgorithmExistsException(algorithm.name());
        }
    }

    /**
     * The given name or, when it is null, the name of the default algorithm: the initial one, or the first by name when
     * the initial one is deleted.
     */
    public String nameOrDefault(String name) {
        if (name != null) {
            return name;
        }
        List<String> names = getAlgorithms().stream().map(ForecastAlgorithm::name).toList();
        return names.isEmpty() || names.contains(ForecastAlgorithm.INITIAL) ? ForecastAlgorithm.INITIAL : names.getFirst();
    }
}
