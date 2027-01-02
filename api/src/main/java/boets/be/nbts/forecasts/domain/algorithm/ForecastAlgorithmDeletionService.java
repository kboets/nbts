package boets.be.nbts.forecasts.domain.algorithm;

import boets.be.nbts.forecasts.domain.ForecastRepository;
import boets.be.nbts.forecasts.review.ForecastReviewRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ForecastAlgorithmDeletionService {

    private final ForecastAlgorithmRepository forecastAlgorithmRepository;
    private final ForecastRepository forecastRepository;
    private final ForecastReviewRepository forecastReviewRepository;

    /**
     * Delete an algorithm with all its forecasts and reviews. The algorithm itself goes last, so the deletion can be
     * repeated when it is interrupted.
     * @return false when there is no algorithm with that name
     * @throws LastAlgorithmException when it is the only algorithm
     */
    public boolean deleteAlgorithm(String name) {
        if (!forecastAlgorithmRepository.existsById(name)) {
            return false;
        }
        if (forecastAlgorithmRepository.count() == 1) {
            throw new LastAlgorithmException(name);
        }
        // the forecasts before the reviews: a forecast without review would be reviewed again
        long forecasts = forecastRepository.deleteByAlgorithm(name);
        long reviews = forecastReviewRepository.deleteByAlgorithm(name);
        forecastAlgorithmRepository.deleteById(name);
        log.info("[FORECASTS] Deleted algorithm {} with the forecasts of {} round(s) and {} review(s)", name, forecasts, reviews);
        return true;
    }
}
