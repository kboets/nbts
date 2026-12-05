package boets.be.nbts.results.domain;

import boets.be.nbts.results.domain.models.Result;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.List;

@Document(collection = "results")
record ResultsEntity(@Id LeagueSeasonRoundId id, List<Result> results) {
}
