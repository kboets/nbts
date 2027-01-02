package boets.be.nbts.forecasts.domain.algorithm;

import boets.be.nbts.NbtsApplication;
import boets.be.nbts.SharedMongoContainer;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoRepositoriesAutoConfiguration;
import org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ForecastAlgorithmRepositoryIntegrationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                    DataMongoRepositoriesAutoConfiguration.class))
            .withUserConfiguration(RepositoryConfiguration.class)
            .withPropertyValues(
                    "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecast_algorithms"));

    @Test
    void storesAlgorithmsWithTheirNameAsKeyAndKeepsChangesAfterARestart() {
        ForecastAlgorithm changed = new ForecastAlgorithm("initial",
                new ForecastAlgorithm.MatchPoints(21, 6, -11), new ForecastAlgorithm.MatchPoints(31, 11, -6),
                new ForecastAlgorithm.NextMatchPoints(12, -13), new ForecastAlgorithm.BoosterPoints(22, 14));

        // sorted before "initial"
        ForecastAlgorithm another = new ForecastAlgorithm("another", changed.homeMatch(), changed.awayMatch(),
                changed.nextMatch(), changed.booster());

        contextRunner.run(context -> {
            ForecastAlgorithmRepository repository = context.getBean(ForecastAlgorithmRepository.class);
            repository.deleteAll();
            ForecastAlgorithmService service = new ForecastAlgorithmService(repository);
            service.storeInitialAlgorithm();

            assertThat(service.getAlgorithms()).containsExactly(ForecastAlgorithm.initial());
            assertThat(context.getBean(MongoTemplate.class).getCollection("forecast_algorithms")
                    .find(new Document("_id", "initial")).first()).isNotNull();

            repository.save(changed);
            assertThat(service.addAlgorithm(another)).isEqualTo(another);
            assertThatThrownBy(() -> service.addAlgorithm(another)).isInstanceOf(AlgorithmExistsException.class);
            assertThatThrownBy(() -> repository.insert(another)).isInstanceOf(DuplicateKeyException.class);
        });

        contextRunner.run(context -> {
            ForecastAlgorithmService service =
                    new ForecastAlgorithmService(context.getBean(ForecastAlgorithmRepository.class));
            service.storeInitialAlgorithm();

            assertThat(service.getAlgorithms()).containsExactly(another, changed);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
