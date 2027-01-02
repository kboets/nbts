package boets.be.nbts.forecasts.domain.algorithm;

import boets.be.nbts.NbtsApplication;
import boets.be.nbts.SharedMongoContainer;
import boets.be.nbts.forecasts.domain.ForecastEntity;
import boets.be.nbts.forecasts.domain.ForecastRepository;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.forecasts.review.ForecastReview;
import boets.be.nbts.forecasts.review.ForecastReviewId;
import boets.be.nbts.forecasts.review.ForecastReviewRepository;
import boets.be.nbts.forecasts.review.MatchOutcome;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoRepositoriesAutoConfiguration;
import org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ForecastAlgorithmDeletionIntegrationTest {

    @Test
    void deletesAnAlgorithmWithOnlyItsOwnForecastsAndReviewsButNeverTheLastOne() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecast_algorithm_deletion"))
                .run(context -> {
                    ForecastAlgorithmRepository algorithms = context.getBean(ForecastAlgorithmRepository.class);
                    ForecastRepository forecasts = context.getBean(ForecastRepository.class);
                    ForecastReviewRepository reviews = context.getBean(ForecastReviewRepository.class);
                    algorithms.deleteAll();
                    forecasts.deleteAll();
                    reviews.deleteAll();
                    ForecastAlgorithm initial = ForecastAlgorithm.initial();
                    ForecastAlgorithm form = new ForecastAlgorithm("form", initial.homeMatch(), initial.awayMatch(),
                            initial.nextMatch(), initial.booster());
                    algorithms.saveAll(List.of(initial, form));
                    forecasts.saveAll(List.of(forecast("initial", 10), forecast("initial", 11), forecast("form", 10)));
                    reviews.saveAll(List.of(review("initial", "Gent"), review("initial", "Brugge"), review("form", "Gent")));
                    ForecastAlgorithmDeletionService service =
                            new ForecastAlgorithmDeletionService(algorithms, forecasts, reviews);

                    assertThat(service.deleteAlgorithm("unknown")).isFalse();
                    assertThat(forecasts.count()).isEqualTo(3);

                    assertThat(service.deleteAlgorithm("initial")).isTrue();
                    assertThat(algorithms.findAll()).containsExactly(form);
                    assertThat(forecasts.findAll()).containsExactly(forecast("form", 10));
                    assertThat(reviews.findAll()).containsExactly(review("form", "Gent"));

                    assertThatThrownBy(() -> service.deleteAlgorithm("form")).isInstanceOf(LastAlgorithmException.class);
                    assertThat(forecasts.count()).isEqualTo(1);
                    assertThat(reviews.count()).isEqualTo(1);

                    // a restart does not bring the deleted algorithm back
                    new ForecastAlgorithmService(algorithms).storeInitialAlgorithm();
                    assertThat(algorithms.findAll()).containsExactly(form);
                });
    }

    private static ForecastEntity forecast(String algorithm, int round) {
        return new ForecastEntity(new ForecastRound(algorithm, round, 144, 2026), List.of());
    }

    private static ForecastReview review(String algorithm, String team) {
        return new ForecastReview(new ForecastReviewId(algorithm, 144, 2026, 10, team), "Jupiler Pro League", "BE", 501,
                LocalDate.of(2026, 12, 13), team, "Kortrijk", true, 2, 15, 180, 3, 1, MatchOutcome.WIN, true,
                Instant.parse("2026-12-19T06:00:00Z"));
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
