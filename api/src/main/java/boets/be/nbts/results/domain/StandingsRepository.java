package boets.be.nbts.results.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

interface StandingsRepository extends MongoRepository<StandingsEntity, LeagueSeasonRoundId> {
}
