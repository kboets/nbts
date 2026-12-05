package boets.be.nbts.results.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

interface ResultsRepository extends MongoRepository<ResultsEntity, LeagueSeasonRoundId> {
}
