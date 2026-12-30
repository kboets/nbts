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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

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
                    ForecastReviewId id = new ForecastReviewId("initial", 144, 2026, 11, "Gent");
                    ForecastReview win = new ForecastReview(id, "Jupiler Pro League", "BE", 501,
                            LocalDate.of(2026, 12, 13), "Gent", "Kortrijk", true, 2, 15, 180, 3, 1,
                            MatchOutcome.WIN, true, Instant.parse("2026-12-19T06:00:00Z"));
                    ForecastReview notPlayed = new ForecastReview(new ForecastReviewId("initial", 144, 2026, 11, "Brugge"),
                            "Jupiler Pro League", "BE", 502, LocalDate.of(2026, 12, 14), "Brugge", "Antwerp", false,
                            null, null, 170, null, null, MatchOutcome.NOT_PLAYED, null,
                            Instant.parse("2026-12-19T06:00:00Z"));

                    repository.save(win);
                    repository.save(notPlayed);

                    assertThat(repository.existsById(id)).isTrue();
                    assertThat(repository.existsById(new ForecastReviewId("initial", 144, 2026, 12, "Gent"))).isFalse();
                    assertThat(repository.findById(id)).contains(win);
                    assertThat(repository.findAll()).containsExactlyInAnyOrder(win, notPlayed);
                });
    }

    @Test
    void findsReviewsByLeagueOutcomeAndMinimumPointsMostRecentFirst() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecast_reviews_query"))
                .run(context -> {
                    ForecastReviewRepository repository = context.getBean(ForecastReviewRepository.class);
                    repository.deleteAll();
                    ForecastReview gentWin = review(144, 11, "Gent", LocalDate.of(2026, 12, 13), MatchOutcome.WIN, 199);
                    ForecastReview brugeLoss = review(144, 12, "Brugge", LocalDate.of(2026, 12, 20), MatchOutcome.LOSS, 210);
                    ForecastReview antwerpWin = review(144, 12, "Antwerp", LocalDate.of(2026, 12, 20), MatchOutcome.WIN, 170);
                    ForecastReview malmoWin = review(113, 25, "Malmo FF", LocalDate.of(2026, 10, 1), MatchOutcome.WIN, 200);
                    repository.saveAll(List.of(gentWin, brugeLoss, antwerpWin, malmoWin));
                    PageRequest firstPage = PageRequest.of(0, 2, ForecastReviewQueryService.REVIEW_ORDER);

                    Page<ForecastReview> all = repository.findReviews(new ReviewFilter("initial", null, null, null), firstPage);
                    assertThat(all.getContent()).containsExactly(antwerpWin, brugeLoss);
                    assertThat(all.getTotalElements()).isEqualTo(4);

                    Page<ForecastReview> league = repository.findReviews(new ReviewFilter("initial", 144, null, null), firstPage);
                    assertThat(league.getContent()).containsExactly(antwerpWin, brugeLoss);
                    assertThat(league.getTotalElements()).isEqualTo(3);
                    assertThat(repository.findReviews(new ReviewFilter("initial", null, MatchOutcome.WIN, null), firstPage)
                            .getContent()).containsExactly(antwerpWin, gentWin);
                    assertThat(repository.findReviews(new ReviewFilter("initial", 113, MatchOutcome.WIN, null), firstPage)
                            .getContent()).containsExactly(malmoWin);
                    assertThat(repository.findReviews(new ReviewFilter("initial", 113, MatchOutcome.LOSS, null), firstPage))
                            .isEmpty();

                    // the minimum points are inclusive
                    Page<ForecastReview> atLeast200 = repository.findReviews(new ReviewFilter("initial", null, null, 200), firstPage);
                    assertThat(atLeast200.getContent()).containsExactly(brugeLoss, malmoWin);
                    assertThat(atLeast200.getTotalElements()).isEqualTo(2);
                    assertThat(repository.findReviews(new ReviewFilter("initial", 144, MatchOutcome.WIN, 180), firstPage)
                            .getContent()).containsExactly(gentWin);
                });
    }

    @Test
    void findsTheReviewedRoundsAndTheReviewsOfSomeRounds() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecast_reviews_rounds"))
                .run(context -> {
                    ForecastReviewRepository repository = context.getBean(ForecastReviewRepository.class);
                    repository.deleteAll();
                    ForecastReview gent = review(144, 14, "Gent", LocalDate.of(2026, 12, 13), MatchOutcome.WIN);
                    ForecastReview brugge = review(144, 14, "Brugge", LocalDate.of(2026, 12, 14), MatchOutcome.LOSS);
                    ForecastReview genk = review(144, 13, "Genk", LocalDate.of(2026, 12, 6), MatchOutcome.WIN);
                    ForecastReview bayern = review(78, 13, "Bayern", LocalDate.of(2026, 12, 13), MatchOutcome.DRAW);
                    repository.saveAll(List.of(gent, brugge, genk, bayern));

                    assertThat(repository.findReviewedRounds("initial")).containsExactlyInAnyOrder(
                            new ReviewedRound(144, 2026, 14), new ReviewedRound(144, 2026, 13),
                            new ReviewedRound(78, 2026, 13));
                    assertThat(repository.findByRounds("initial", List.of(new ReviewedRound(144, 2026, 14),
                            new ReviewedRound(78, 2026, 13)))).containsExactlyInAnyOrder(gent, brugge, bayern);
                    assertThat(repository.findByRounds("initial", List.of(new ReviewedRound(144, 2025, 14)))).isEmpty();
                    assertThat(repository.findByRounds("initial", List.of())).isEmpty();
                });
    }

    @Test
    void keepsTheReviewsOfAlgorithmsApart() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecast_reviews_algorithms"))
                .run(context -> {
                    ForecastReviewRepository repository = context.getBean(ForecastReviewRepository.class);
                    repository.deleteAll();
                    ForecastReview initial = review(144, 14, "Gent", LocalDate.of(2026, 12, 13), MatchOutcome.WIN);
                    ForecastReview other = new ForecastReview(new ForecastReviewId("other", 144, 2026, 15, "Gent"), "League 144",
                            "BE", 1500, LocalDate.of(2026, 12, 20), "Gent", "Opponent", true, 1, 10, 170, 1, 0,
                            MatchOutcome.WIN, true, Instant.parse("2026-12-21T06:00:00Z"));
                    repository.saveAll(List.of(initial, other));
                    ReviewedRound round14 = new ReviewedRound(144, 2026, 14);
                    ReviewedRound round15 = new ReviewedRound(144, 2026, 15);

                    assertThat(repository.findReviews(new ReviewFilter("other", null, null, null), PageRequest.of(0, 10)))
                            .containsExactly(other);
                    assertThat(repository.findReviewedRounds("initial")).containsExactly(round14);
                    assertThat(repository.findReviewedRounds("other")).containsExactly(round15);
                    assertThat(repository.findByRounds("other", List.of(round14, round15))).containsExactly(other);
                });
    }

    private static ForecastReview review(int leagueId, int round, String team, LocalDate matchDate,
                                         MatchOutcome outcome) {
        return review(leagueId, round, team, matchDate, outcome, 170);
    }

    private static ForecastReview review(int leagueId, int round, String team, LocalDate matchDate,
                                         MatchOutcome outcome, int points) {
        return new ForecastReview(new ForecastReviewId("initial", leagueId, 2026, round, team), "League " + leagueId, "BE",
                round * 100, matchDate, team, "Opponent", true, 1, 10, points, 1, 0, outcome,
                outcome == MatchOutcome.WIN, Instant.parse("2026-12-21T06:00:00Z"));
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
