package boets.be.nbts.results.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "currentRounds")
record CurrentRoundEntity(@Id CurrentRoundId id, int round) {
}
