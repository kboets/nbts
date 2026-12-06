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

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ResultsRepositoryIntegrationTest {

    private static final Instant FETCHED_AT = Instant.parse("2026-12-06T10:15:30Z");

    @Test
    void savesResultsPerRoundAndFindsAllRoundsOfLeagueAndSeason() {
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
                    ResultsEntity round5 = new ResultsEntity(new LeagueSeasonRoundId(113, 2026, 5), List.of(played), FETCHED_AT);
                    ResultsEntity round6 = new ResultsEntity(new LeagueSeasonRoundId(113, 2026, 6), List.of(upcoming), FETCHED_AT);
                    ResultsEntity otherSeason = new ResultsEntity(new LeagueSeasonRoundId(113, 2025, 5), List.of(played), FETCHED_AT);
                    ResultsEntity otherLeague = new ResultsEntity(new LeagueSeasonRoundId(39, 2026, 5), List.of(played), FETCHED_AT);

                    repository.saveAll(List.of(round5, round6, otherSeason, otherLeague));

                    assertThat(repository.existsById(new LeagueSeasonRoundId(113, 2026, 6))).isTrue();
                    assertThat(repository.existsById(new LeagueSeasonRoundId(113, 2026, 7))).isFalse();
                    assertThat(repository.findById(round6.id())).contains(round6);
                    assertThat(repository.findByLeagueIdAndSeason(113, 2026)).containsExactlyInAnyOrder(round5, round6);

                    // saving a round again replaces its results
                    ResultsEntity round6Updated = new ResultsEntity(round6.id(), List.of(upcoming, played), FETCHED_AT.plusSeconds(3600));
                    repository.save(round6Updated);
                    assertThat(repository.findById(round6.id())).contains(round6Updated);
                    assertThat(repository.count()).isEqualTo(4);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
