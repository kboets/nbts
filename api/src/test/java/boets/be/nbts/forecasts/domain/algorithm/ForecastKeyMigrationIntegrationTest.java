package boets.be.nbts.forecasts.domain.algorithm;

import boets.be.nbts.NbtsApplication;
import boets.be.nbts.SharedMongoContainer;
import boets.be.nbts.forecasts.domain.ForecastEntity;
import boets.be.nbts.forecasts.domain.ForecastRepository;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.forecasts.review.ForecastReview;
import boets.be.nbts.forecasts.review.ForecastReviewId;
import boets.be.nbts.forecasts.review.ForecastReviewRepository;
import boets.be.nbts.forecasts.review.MatchOutcome;
import com.mongodb.client.MongoCollection;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ForecastKeyMigrationIntegrationTest {

    @Test
    void addsTheInitialAlgorithmToOldKeysAndKeepsTheContent() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class,
                        DataMongoRepositoriesAutoConfiguration.class))
                .withUserConfiguration(RepositoryConfiguration.class)
                .withPropertyValues(
                        "spring.mongodb.uri=" + SharedMongoContainer.uriForDatabase("nbts_forecast_key_migration"))
                .run(context -> {
                    ForecastRepository forecasts = context.getBean(ForecastRepository.class);
                    ForecastReviewRepository reviews = context.getBean(ForecastReviewRepository.class);
                    MongoTemplate mongoTemplate = context.getBean(MongoTemplate.class);
                    forecasts.deleteAll();
                    reviews.deleteAll();
                    ForecastEntity first = forecast("initial", 7, 180);
                    ForecastEntity interrupted = forecast("initial", 8, 170);
                    ForecastEntity other = forecast("other", 7, 20);
                    ForecastReview review = new ForecastReview(new ForecastReviewId("initial", 144, 2026, 7, "Gent"),
                            "League", "BE", 507, LocalDate.of(2026, 9, 13), "Gent", "Brugge", true, 1, 2, 180, 2, 0,
                            MatchOutcome.WIN, true, Instant.parse("2026-09-14T06:00:00Z"));
                    forecasts.saveAll(List.of(first, interrupted, other));
                    reviews.save(review);
                    MongoCollection<Document> stored = mongoTemplate.getCollection("forecasts");
                    MongoCollection<Document> storedReviews = mongoTemplate.getCollection("forecast_reviews");
                    // round 7 only has its old key; round 8 has both, as after an interrupted migration
                    withOldKey(stored, new Document("round", 7).append("leagueId", 144).append("season", 2026), true);
                    withOldKey(stored, new Document("round", 8).append("leagueId", 144).append("season", 2026), false);
                    withOldKey(storedReviews, new Document("leagueId", 144).append("season", 2026).append("round", 7)
                            .append("team", "Gent"), true);
                    assertThat(forecasts.existsById(first.id())).isFalse();
                    assertThat(reviews.existsById(review.id())).isFalse();

                    ForecastKeyMigration migration = new ForecastKeyMigration(mongoTemplate);
                    migration.addAlgorithmToKeys();
                    migration.addAlgorithmToKeys();

                    assertThat(forecasts.findById(first.id())).contains(first);
                    assertThat(reviews.findById(review.id())).contains(review);
                    assertThat(forecasts.findAll()).containsExactlyInAnyOrder(first, interrupted, other);
                    assertThat(reviews.findAll()).containsExactly(review);
                });
    }

    /** Stores the document of the initial algorithm with the key of version 1.4.0 and before. */
    private static void withOldKey(MongoCollection<Document> collection, Document oldKey, boolean deleteNew) {
        Document newKey = new Document("algorithm", "initial");
        newKey.putAll(oldKey);
        Document document = collection.find(new Document("_id", newKey)).first();
        assertThat(document).isNotNull();
        document.put("_id", oldKey);
        collection.insertOne(document);
        if (deleteNew) {
            collection.deleteOne(new Document("_id", newKey));
        }
    }

    private static ForecastEntity forecast(String algorithm, int round, int points) {
        ForecastDetail detail = new ForecastDetail(LocalDate.of(2026, 9, 13), "Gent", "Gent", "Brugge", 0, 0, points, 0,
                points, "<p>" + points + "</p>", 500 + round, 1, 2);
        return new ForecastEntity(new ForecastRound(algorithm, round, 144, 2026),
                List.of(new Forecast("League", "BE", round, List.of(detail))));
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = NbtsApplication.class)
    static class RepositoryConfiguration {
    }
}
