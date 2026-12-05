package boets.be.nbts.forecasts.domain;

import boets.be.nbts.NbtsApplication;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoRepositoriesAutoConfiguration;
import org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class ForecastRepositoryIntegrationTest {

    @Container
    static final GenericContainer<?> mongo = new GenericContainer<>(DockerImageName.parse("mongo:8.0"))
            .withExposedPorts(27017);

    @Test
    void createsReadsUpdatesAndDeletesForecastsByLeagueRoundAndSeason() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.host=" + mongo.getHost(),
                        "spring.mongodb.port=" + mongo.getMappedPort(27017),
                        "spring.mongodb.database=nbts")
                .run(context -> {
                    ForecastRepository repository = context.getBean(ForecastRepository.class);
                    ForecastRound id = new ForecastRound(7, 42, 2025);
                    ForecastRound otherSeason = new ForecastRound(7, 42, 2026);
                    ForecastDetail detail = new ForecastDetail(LocalDate.of(2025, 5, 1),
                            "Home", "Home", "Away", 3, 2, 5, null, 5, "<p>5</p>");
                    Forecast forecast = new Forecast("League", "BE", 7, List.of(detail));
                    ForecastEntity entity = new ForecastEntity(id, List.of(forecast));
                    ForecastEntity other = new ForecastEntity(otherSeason, List.of(forecast));

                    repository.save(entity);
                    repository.save(other);
                    assertThat(repository.findById(id)).contains(entity);
                    assertThat(repository.findAll()).containsExactlyInAnyOrder(entity, other);

                    ForecastEntity updated = new ForecastEntity(id, List.of(forecast.withForecastDetails(List.of())));
                    repository.save(updated);
                    assertThat(repository.findById(id)).contains(updated);
                    assertThat(repository.count()).isEqualTo(2);

                    repository.deleteById(id);
                    assertThat(repository.findById(id)).isEmpty();
                    assertThat(repository.findById(otherSeason)).contains(other);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
