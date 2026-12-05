package boets.be.nbts.results.domain;

import boets.be.nbts.NbtsApplication;
import boets.be.nbts.SharedMongoContainer;
import boets.be.nbts.results.domain.models.Result;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoRepositoriesAutoConfiguration;
import org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ResultsRepositoryIntegrationTest {

    @Test
    void savesAndReadsResultsByLeagueSeasonAndCurrentRound() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_results"))
                .run(context -> {
                    ResultsRepository repository = context.getBean(ResultsRepository.class);
                    repository.deleteAll();
                    Result played = new Result(1494118, "Allsvenskan", "Hammarby FF", "Mjallby AIF", 3, 0,
                            LocalDate.of(2026, 4, 4), "FT", true, false, 5, false);
                    Result upcoming = new Result(1494119, "Allsvenskan", "AIK", "Malmo FF", null, null,
                            LocalDate.of(2026, 4, 11), "NS", false, false, 6, true);
                    LeagueSeasonRoundId round6 = new LeagueSeasonRoundId(113, 2026, 6);
                    LeagueSeasonRoundId round7 = new LeagueSeasonRoundId(113, 2026, 7);
                    LeagueSeasonRoundId otherSeason = new LeagueSeasonRoundId(113, 2025, 6);

                    repository.save(new ResultsEntity(round6, List.of(played, upcoming)));
                    repository.save(new ResultsEntity(otherSeason, List.of(played)));

                    assertThat(repository.findById(round6)).contains(new ResultsEntity(round6, List.of(played, upcoming)));
                    assertThat(repository.findById(otherSeason)).contains(new ResultsEntity(otherSeason, List.of(played)));
                    assertThat(repository.findById(round7)).isEmpty();
                    assertThat(repository.count()).isEqualTo(2);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
