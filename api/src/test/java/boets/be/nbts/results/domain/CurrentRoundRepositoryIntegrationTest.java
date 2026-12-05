package boets.be.nbts.results.domain;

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

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CurrentRoundRepositoryIntegrationTest {

    @Test
    void savesAndReadsCurrentRoundByDateAndLeague() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_current_rounds"))
                .run(context -> {
                    CurrentRoundRepository repository = context.getBean(CurrentRoundRepository.class);
                    repository.deleteAll();
                    CurrentRoundId today = new CurrentRoundId(LocalDate.of(2026, 12, 5), 113);
                    CurrentRoundId yesterday = new CurrentRoundId(LocalDate.of(2026, 12, 4), 113);
                    CurrentRoundId otherLeague = new CurrentRoundId(LocalDate.of(2026, 12, 5), 39);

                    repository.save(new CurrentRoundEntity(today, 12));
                    repository.save(new CurrentRoundEntity(yesterday, 11));
                    repository.save(new CurrentRoundEntity(otherLeague, 15));

                    assertThat(repository.findById(today)).contains(new CurrentRoundEntity(today, 12));
                    assertThat(repository.findById(yesterday)).contains(new CurrentRoundEntity(yesterday, 11));
                    assertThat(repository.findById(otherLeague)).contains(new CurrentRoundEntity(otherLeague, 15));

                    repository.save(new CurrentRoundEntity(today, 13));
                    assertThat(repository.findById(today)).contains(new CurrentRoundEntity(today, 13));
                    assertThat(repository.count()).isEqualTo(3);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
