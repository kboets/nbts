package boets.be.nbts.forecasts.review;

import boets.be.nbts.NbtsApplication;
import boets.be.nbts.SharedMongoContainer;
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

import static org.assertj.core.api.Assertions.assertThat;

class ForecastReviewRepositoryIntegrationTest {

    @Test
    void storesAndReadsReviewsByLeagueSeasonRoundAndTeam() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecast_reviews"))
                .run(context -> {
                    ForecastReviewRepository repository = context.getBean(ForecastReviewRepository.class);
                    repository.deleteAll();
                    ForecastReviewId id = new ForecastReviewId(144, 2026, 11, "Gent");
                    ForecastReview win = new ForecastReview(id, "Jupiler Pro League", "BE", 501,
                            LocalDate.of(2026, 12, 13), "Gent", "Kortrijk", true, 2, 15, 180, 3, 1,
                            MatchOutcome.WIN, true, Instant.parse("2026-12-19T06:00:00Z"));
                    ForecastReview notPlayed = new ForecastReview(new ForecastReviewId(144, 2026, 11, "Brugge"),
                            "Jupiler Pro League", "BE", 502, LocalDate.of(2026, 12, 14), "Brugge", "Antwerp", false,
                            null, null, 170, null, null, MatchOutcome.NOT_PLAYED, null,
                            Instant.parse("2026-12-19T06:00:00Z"));

                    repository.save(win);
                    repository.save(notPlayed);

                    assertThat(repository.existsById(id)).isTrue();
                    assertThat(repository.existsById(new ForecastReviewId(144, 2026, 12, "Gent"))).isFalse();
                    assertThat(repository.findById(id)).contains(win);
                    assertThat(repository.findAll()).containsExactlyInAnyOrder(win, notPlayed);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
