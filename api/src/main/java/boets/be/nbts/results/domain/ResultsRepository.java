package boets.be.nbts.results.domain;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

interface ResultsRepository extends MongoRepository<ResultsEntity, LeagueSeasonRoundId> {

    @Query("{ '_id.leagueId': ?0, '_id.season': ?1 }")
    List<ResultsEntity> findByLeagueIdAndSeason(int leagueId, int season);
}
