package boets.be.nbts.results.domain;

import org.springframework.data.mongodb.repository.MongoRepository;

interface CurrentRoundRepository extends MongoRepository<CurrentRoundEntity, CurrentRoundId> {
}
