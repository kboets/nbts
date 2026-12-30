package boets.be.nbts.forecasts.domain;

import boets.be.nbts.NbtsApplication;
import boets.be.nbts.SharedMongoContainer;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class ForecastRepositoryIntegrationTest {

    @Test
    void createsReadsUpdatesAndDeletesForecastsByLeagueRoundAndSeason() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecasts"))
                .run(context -> {
                    ForecastRepository repository = context.getBean(ForecastRepository.class);
                    repository.deleteAll();
                    ForecastRound id = new ForecastRound("initial", 7, 42, 2025);
                    ForecastRound otherSeason = new ForecastRound("initial", 7, 42, 2026);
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

    @Test
    void findsForecastDetailsAbovePointsOrderedDescendingWithPagination() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecasts_top"))
                .run(context -> {
                    ForecastRepository repository = context.getBean(ForecastRepository.class);
                    repository.deleteAll();
                    repository.save(new ForecastEntity(new ForecastRound("initial", 10, 1, 2026), List.of(
                            new Forecast("League A", "BE", 10, List.of(detail("A1", 150), detail("A2", 100), detail("A3", 90))),
                            new Forecast("League A", "BE", 10, List.of(detail("A4", 120))))));
                    repository.save(new ForecastEntity(new ForecastRound("initial", 11, 2, 2026), List.of(
                            new Forecast("League B", "NL", 11, List.of(detail("B1", 200), detail("B2", 101))))));

                    Page<RoundForecastDetail> first = repository.findForecastDetailsAbovePoints("initial", 100, PageRequest.of(0, 2));
                    assertThat(first.getTotalElements()).isEqualTo(4);
                    assertThat(first.getTotalPages()).isEqualTo(2);
                    assertThat(first.getContent()).extracting(f -> f.forecastDetail().team())
                            .containsExactly("B1", "A1");
                    assertThat(first.getContent().getFirst().leagueName()).isEqualTo("League B");
                    assertThat(first.getContent().getFirst().forecastRound())
                            .isEqualTo(new ForecastRound("initial", 11, 2, 2026));

                    Page<RoundForecastDetail> second = repository.findForecastDetailsAbovePoints("initial", 100, PageRequest.of(1, 2));
                    assertThat(second.getContent()).extracting(f -> f.forecastDetail().team())
                            .containsExactly("A4", "B2");
                });
    }

    @Test
    void findsHighestForecastDetailPerRoundOrderedDescendingWithPagination() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecasts_top_per_round"))
                .run(context -> {
                    ForecastRepository repository = context.getBean(ForecastRepository.class);
                    repository.deleteAll();
                    // best of round 10 league 1 sits in the second forecast of the list
                    repository.save(new ForecastEntity(new ForecastRound("initial", 10, 1, 2026), List.of(
                            new Forecast("League A", "BE", 10, List.of(detail("A1", 40), detail("A2", 80))),
                            new Forecast("League A", "BE", 10, List.of(detail("A3", 95))))));
                    repository.save(new ForecastEntity(new ForecastRound("initial", 11, 1, 2026), List.of(
                            new Forecast("League A", "BE", 11, List.of(detail("A4", 20), detail("A5", 30))))));
                    repository.save(new ForecastEntity(new ForecastRound("initial", 11, 2, 2026), List.of(
                            new Forecast("League B", "NL", 11, List.of(detail("B1", 150), detail("B2", 60))))));
                    // a round without forecasts has no highest forecast and is left out
                    repository.save(new ForecastEntity(new ForecastRound("initial", 12, 2, 2026), List.of()));

                    Page<RoundForecastDetail> first = repository.findHighestForecastDetailPerRound("initial", PageRequest.of(0, 2));
                    assertThat(first.getTotalElements()).isEqualTo(3);
                    assertThat(first.getTotalPages()).isEqualTo(2);
                    assertThat(first.getContent()).extracting(f -> f.forecastDetail().team())
                            .containsExactly("B1", "A3");
                    assertThat(first.getContent()).extracting(RoundForecastDetail::leagueName, RoundForecastDetail::forecastRound)
                            .containsExactly(tuple("League B", new ForecastRound("initial", 11, 2, 2026)),
                                    tuple("League A", new ForecastRound("initial", 10, 1, 2026)));

                    Page<RoundForecastDetail> second = repository.findHighestForecastDetailPerRound("initial", PageRequest.of(1, 2));
                    assertThat(second.getContent()).extracting(f -> f.forecastDetail().team())
                            .containsExactly("A5");
                    assertThat(second.getContent().getFirst().forecastDetail().totalPoints()).isEqualTo(30);
                });
    }

    @Test
    void findsAllForecastDetailsOfNextRoundPerLeagueOrderedDescendingWithPagination() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecasts_next_round"))
                .run(context -> {
                    ForecastRepository repository = context.getBean(ForecastRepository.class);
                    repository.deleteAll();
                    LocalDate today = LocalDate.of(2026, 8, 15);
                    LocalDate yesterday = today.minusDays(1);
                    LocalDate tomorrow = today.plusDays(1);
                    // league 1: previous season has a higher round number, but the latest season wins
                    repository.save(new ForecastEntity(new ForecastRound("initial", 30, 1, 2025), List.of(
                            new Forecast("League A", "BE", 30, List.of(detail("OLD_SEASON", 500, tomorrow))))));
                    repository.save(new ForecastEntity(new ForecastRound("initial", 10, 1, 2026), List.of(
                            new Forecast("League A", "BE", 10, List.of(detail("PLAYED", 400, tomorrow))))));
                    // match boundary: yesterday is dropped, today and tomorrow are kept
                    repository.save(new ForecastEntity(new ForecastRound("initial", 11, 1, 2026), List.of(
                            new Forecast("League A", "BE", 11, List.of(detail("A1", 40, tomorrow),
                                    detail("A2", 120, today), detail("A0_YESTERDAY", 300, yesterday))),
                            new Forecast("League A", "BE", 11, List.of(detail("A3", 75, tomorrow))))));
                    // league 2: only one round stored
                    repository.save(new ForecastEntity(new ForecastRound("initial", 5, 2, 2026), List.of(
                            new Forecast("League B", "NL", 5, List.of(detail("B1", 90, tomorrow),
                                    detail("B2", -10, today))))));
                    // league 3: latest round already played (e.g. end of season), so the league is left out
                    repository.save(new ForecastEntity(new ForecastRound("initial", 20, 3, 2026), List.of(
                            new Forecast("League C", "FR", 20, List.of(detail("STALE", 250, yesterday))))));

                    Page<RoundForecastDetail> first = repository.findNextRoundForecastDetails("initial", today, null, PageRequest.of(0, 3));
                    assertThat(first.getTotalElements()).isEqualTo(5);
                    assertThat(first.getTotalPages()).isEqualTo(2);
                    assertThat(first.getContent()).extracting(f -> f.forecastDetail().team())
                            .containsExactly("A2", "B1", "A3");
                    assertThat(first.getContent()).extracting(RoundForecastDetail::leagueName, RoundForecastDetail::forecastRound)
                            .containsExactly(tuple("League A", new ForecastRound("initial", 11, 1, 2026)),
                                    tuple("League B", new ForecastRound("initial", 5, 2, 2026)),
                                    tuple("League A", new ForecastRound("initial", 11, 1, 2026)));

                    Page<RoundForecastDetail> second = repository.findNextRoundForecastDetails("initial", today, null, PageRequest.of(1, 3));
                    assertThat(second.getContent()).extracting(f -> f.forecastDetail().team())
                            .containsExactly("A1", "B2");

                    // minimum points is inclusive (B1 has exactly 90) and the total only counts the kept forecasts;
                    // forecasts of played matches or stale rounds stay out, whatever their points
                    Page<RoundForecastDetail> minPoints = repository.findNextRoundForecastDetails("initial", today, 90, PageRequest.of(0, 3));
                    assertThat(minPoints.getTotalElements()).isEqualTo(2);
                    assertThat(minPoints.getContent()).extracting(f -> f.forecastDetail().team())
                            .containsExactly("A2", "B1");
                });
    }

    @Test
    void findsForecastDetailsWithMinPointsWithTheirRoundAndKeepsTheMatchId() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecasts_min_points"))
                .run(context -> {
                    ForecastRepository repository = context.getBean(ForecastRepository.class);
                    repository.deleteAll();
                    ForecastDetail withMatchId = new ForecastDetail(LocalDate.of(2026, 5, 1), "A1", "A1", "Opponent",
                            0, 0, 170, 10, 160, "<p></p>", 501, 2, 15);
                    repository.save(new ForecastEntity(new ForecastRound("initial", 10, 1, 2026), List.of(
                            new Forecast("League A", "BE", 10, List.of(withMatchId, detail("A2", 159))))));
                    repository.save(new ForecastEntity(new ForecastRound("initial", 11, 2, 2025), List.of(
                            new Forecast("League B", "NL", 11, List.of(detail("B1", 200))))));

                    List<RoundForecastDetail> details = repository.findForecastDetailsWithMinPoints(160);

                    assertThat(details).containsExactlyInAnyOrder(
                            new RoundForecastDetail(new ForecastRound("initial", 10, 1, 2026), "League A", "BE", withMatchId),
                            new RoundForecastDetail(new ForecastRound("initial", 11, 2, 2025), "League B", "NL", detail("B1", 200)));
                    assertThat(repository.findById(new ForecastRound("initial", 10, 1, 2026)).orElseThrow()
                            .forecasts().getFirst().forecastDetails().getFirst().matchId()).isEqualTo(501);
                });
    }

    @Test
    void findsPlayedRoundsWithoutAForecastThatReachesThePoints() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecasts_below_points"))
                .run(context -> {
                    ForecastRepository repository = context.getBean(ForecastRepository.class);
                    repository.deleteAll();
                    LocalDate friday = LocalDate.of(2026, 5, 1);
                    LocalDate sunday = LocalDate.of(2026, 5, 3);
                    ForecastRound below = new ForecastRound("initial", 10, 1, 2026);
                    repository.save(new ForecastEntity(below, List.of(
                            new Forecast("League A", "BE", 10, List.of(detail("A1", 159, friday), detail("A2", -20, sunday))))));
                    repository.save(new ForecastEntity(new ForecastRound("initial", 11, 1, 2026), List.of(
                            new Forecast("League A", "BE", 11, List.of(detail("A1", 160, friday), detail("A2", 20, friday))))));

                    assertThat(repository.findRoundsBelowPoints("initial", 160, sunday.plusDays(1))).containsExactly(below);
                    // the last match of the round is not before the date
                    assertThat(repository.findRoundsBelowPoints("initial", 160, sunday)).isEmpty();
                });
    }

    @Test
    void keepsTheForecastsOfAlgorithmsApart() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecasts_algorithms"))
                .run(context -> {
                    ForecastRepository repository = context.getBean(ForecastRepository.class);
                    repository.deleteAll();
                    ForecastRound initial = new ForecastRound("initial", 10, 1, 2026);
                    ForecastRound other = new ForecastRound("other", 10, 1, 2026);
                    repository.save(new ForecastEntity(initial, List.of(
                            new Forecast("League A", "BE", 10, List.of(detail("A1", 150))))));
                    repository.save(new ForecastEntity(other, List.of(
                            new Forecast("League A", "BE", 10, List.of(detail("A1", 155))))));
                    PageRequest page = PageRequest.of(0, 10);
                    LocalDate before = LocalDate.of(2026, 4, 1);

                    for (ForecastRound round : List.of(initial, other)) {
                        String algorithm = round.algorithm();
                        for (Page<RoundForecastDetail> found : List.of(
                                repository.findForecastDetailsAbovePoints(algorithm, 100, page),
                                repository.findHighestForecastDetailPerRound(algorithm, page),
                                repository.findNextRoundForecastDetails(algorithm, before, null, page))) {
                            assertThat(found.getTotalElements()).isEqualTo(1);
                            assertThat(found.getContent()).extracting(RoundForecastDetail::forecastRound).containsExactly(round);
                        }
                        assertThat(repository.findRoundsBelowPoints(algorithm, 160, LocalDate.of(2026, 6, 1)))
                                .containsExactly(round);
                    }
                    // the forecasts of all algorithms are reviewed
                    assertThat(repository.findForecastDetailsWithMinPoints(150)).extracting(RoundForecastDetail::forecastRound)
                            .containsExactlyInAnyOrder(initial, other);
                });
    }

    private static ForecastDetail detail(String team, int totalPoints) {
        return detail(team, totalPoints, LocalDate.of(2026, 5, 1));
    }

    private static ForecastDetail detail(String team, int totalPoints, LocalDate nextMatchDate) {
        return new ForecastDetail(nextMatchDate, team, team, "Opponent", 0, 0, totalPoints, 0,
                totalPoints, "<p></p>");
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
