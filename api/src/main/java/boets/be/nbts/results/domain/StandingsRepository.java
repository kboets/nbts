package boets.be.nbts.results.domain;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

interface StandingsRepository extends MongoRepository<StandingsEntity, LeagueSeasonRoundId> {

    /**
     * Standings without a round in their key are left out: they were stored when that field was still called
     * currentRound, and cannot be read as a {@link StandingsEntity}.
     */
    @Query("{ '_id.leagueId': ?0, '_id.season': ?1, '_id.round': { $ne: null } }")
    List<StandingsEntity> findByLeagueIdAndSeason(int leagueId, int season);
}
