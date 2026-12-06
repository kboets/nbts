package boets.be.nbts.results.domain;

import boets.be.nbts.results.domain.models.Result;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * The results of one round of a league and season.
 *
 * @param fetchedAt when the results were fetched from the API; null for results stored before it was recorded
 */
@Document(collection = "results")
record ResultsEntity(@Id LeagueSeasonRoundId id, List<Result> results, Instant fetchedAt) {
}
