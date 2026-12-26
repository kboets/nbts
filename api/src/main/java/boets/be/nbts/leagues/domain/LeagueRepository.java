package boets.be.nbts.leagues.domain;

import org.springframework.data.repository.CrudRepository;
import java.util.List;
import java.util.Optional;

public interface LeagueRepository extends CrudRepository<LeagueEntity, Integer> {
    List<LeagueEntity> findByCountryCodeAndSeason(String countryCode, int season);
    List<LeagueEntity> findByCountryCodeAndActive(String countryCode, boolean active);
    List<LeagueEntity> findByCurrentAndActive(boolean current, boolean active);
    Optional<LeagueEntity> findByLeagueId(int leagueId);
}
