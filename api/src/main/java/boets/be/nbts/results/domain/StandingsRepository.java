package boets.be.nbts.results.domain;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

interface StandingsRepository extends MongoRepository<StandingsEntity, LeagueSeasonRoundId> {

    @Query("{ '_id.leagueId': ?0, '_id.season': ?1 }")
    List<StandingsEntity> findByLeagueIdAndSeason(int leagueId, int season);
}
