package boets.be.nbts.results.domain;

import boets.be.nbts.results.domain.models.Standing;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.List;

@Document(collection = "standings")
record StandingsEntity(@Id LeagueSeasonRoundId id, List<Standing> standings) {
}
