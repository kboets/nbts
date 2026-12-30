package boets.be.nbts.forecasts.domain.algorithm;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Adds the name of the algorithm to the key of the forecasts and reviews stored before there were more algorithms:
 * they were all calculated with the initial one.
 * MongoDB cannot change a key, so every document is stored again with its new key before the old one is deleted. That
 * makes it safe to repeat after an interruption; without old keys it does nothing.
 * This runs while the application starts, before any request is handled or any job runs.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class ForecastKeyMigration {

    private static final List<String> COLLECTIONS = List.of("forecasts", "forecast_reviews");
    private static final Bson WITHOUT_ALGORITHM = Filters.and(
            Filters.exists("_id.round"), Filters.exists("_id.algorithm", false));

    private final MongoTemplate mongoTemplate;

    @PostConstruct
    void addAlgorithmToKeys() {
        for (String name : COLLECTIONS) {
            MongoCollection<Document> collection = mongoTemplate.getCollection(name);
            int migrated = 0;
            for (Document document : collection.find(WITHOUT_ALGORITHM)) {
                addAlgorithmToKey(collection, document);
                migrated++;
            }
            if (migrated > 0) {
                log.info("[FORECASTS] Added algorithm {} to the key of {} document(s) in {}",
                        ForecastAlgorithm.INITIAL, migrated, name);
            }
        }
    }

    private static void addAlgorithmToKey(MongoCollection<Document> collection, Document document) {
        Document oldKey = document.get("_id", Document.class);
        // the order of the fields matters: the algorithm is the first field of both keys
        Document newKey = new Document("algorithm", ForecastAlgorithm.INITIAL);
        newKey.putAll(oldKey);
        // a document that already has the new key is kept: it was copied before an interruption
        if (collection.find(Filters.eq("_id", newKey)).first() == null) {
            Document copy = new Document(document);
            copy.put("_id", newKey);
            collection.insertOne(copy);
        }
        collection.deleteOne(Filters.eq("_id", oldKey));
    }
}
