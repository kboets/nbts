package boets.be.nbts.results.domain;

import boets.be.nbts.NbtsApplication;
import boets.be.nbts.SharedMongoContainer;
import boets.be.nbts.results.domain.models.Standing;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoRepositoriesAutoConfiguration;
import org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StandingsRepositoryIntegrationTest {

    @Test
    void savesAndReadsStandingsByLeagueSeasonAndCurrentRound() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_standings"))
                .run(context -> {
                    StandingsRepository repository = context.getBean(StandingsRepository.class);
                    repository.deleteAll();
                    Standing first = new Standing(113, 2026, 1, "Hammarby FF", 363, 18, 8, 6, 0, 2, LocalDate.of(2026, 5, 1));
                    Standing second = new Standing(113, 2026, 2, "Malmo FF", 375, 16, 8, 5, 1, 2, LocalDate.of(2026, 5, 1));
                    LeagueSeasonRoundId round8 = new LeagueSeasonRoundId(113, 2026, 8);
                    LeagueSeasonRoundId round9 = new LeagueSeasonRoundId(113, 2026, 9);
                    LeagueSeasonRoundId otherLeague = new LeagueSeasonRoundId(39, 2026, 8);

                    repository.save(new StandingsEntity(round8, List.of(first, second)));
                    repository.save(new StandingsEntity(otherLeague, List.of(first)));

                    assertThat(repository.findById(round8)).contains(new StandingsEntity(round8, List.of(first, second)));
                    assertThat(repository.findById(otherLeague)).contains(new StandingsEntity(otherLeague, List.of(first)));
                    assertThat(repository.findById(round9)).isEmpty();
                    assertThat(repository.count()).isEqualTo(2);

                    repository.save(new StandingsEntity(round9, List.of(second)));
                    repository.save(new StandingsEntity(new LeagueSeasonRoundId(113, 2025, 8), List.of(first)));
                    assertThat(repository.findByLeagueIdAndSeason(113, 2026)).extracting(StandingsEntity::id)
                            .containsExactlyInAnyOrder(round8, round9);

                    // stored when the round in the key was still called currentRound: cannot be read as an entity
                    context.getBean(MongoTemplate.class).getCollection("standings").insertOne(new Document("_id",
                            new Document("leagueId", 113).append("season", 2026).append("currentRound", 7))
                            .append("standings", List.of()));
                    assertThat(repository.findByLeagueIdAndSeason(113, 2026)).extracting(StandingsEntity::id)
                            .containsExactlyInAnyOrder(round8, round9);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
