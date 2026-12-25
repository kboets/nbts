package boets.be.nbts.results.domain;

import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;
import boets.be.nbts.results.web.StandingClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class StandingService {

    private final StandingClient standingClientService;
    private final RoundService roundService;
    private final StandingsRepository standingsRepository;

    @Cacheable(value = "standings", key = "#league + ':' + #season")
    public List<Standing> getStandingsByLeagueAndSeason(int league, int season) {
        // get the current round (persisted per day and league)
        int currentRound = roundService.getCurrentRound(league, season);
        return getStoredOrFetchedStandings(league, season, currentRound);
    }

    /**
     * Standings for a given round: the standings stored for that round, or else the standings fetched now, which are
     * stored for that round. Used for a round that is not (yet) the current round of the API, e.g. the next round
     * once the current round has been played.
     */
    @Cacheable(value = "standings", key = "#league + ':' + #season + ':' + #round")
    public List<Standing> getStandingsByLeagueSeasonAndRound(int league, int season, int round) {
        return getStoredOrFetchedStandings(league, season, round);
    }

    /**
     * Standings stored for a given round, without fetching them: empty when none were stored for that round.
     */
    public Optional<List<Standing>> findStoredStandings(int league, int season, int round) {
        return standingsRepository.findById(new LeagueSeasonRoundId(league, season, round))
                .map(StandingsEntity::standings);
    }

    /**
     * All standings stored for a league and season, without fetching them, ordered by round. Rounds for which no
     * standings were stored are missing.
     */
    public List<RoundStandings> findStoredStandingsPerRound(int league, int season) {
        return standingsRepository.findByLeagueIdAndSeason(league, season).stream()
                .map(entity -> new RoundStandings(entity.id().round(), entity.standings()))
                .sorted(Comparator.comparingInt(RoundStandings::round))
                .toList();
    }

    private List<Standing> getStoredOrFetchedStandings(int league, int season, int round) {
        LeagueSeasonRoundId id = new LeagueSeasonRoundId(league, season, round);

        // standings already persisted for this league, season and round
        if (round > 0) {
            var storedStandings = standingsRepository.findById(id);
            if (storedStandings.isPresent()) {
                log.debug("Using stored standings for league {}, season {} and round {}", league, season, round);
                return storedStandings.get().standings();
            }
        }

        log.debug("Fetching standings for league {} and season {}", league, season);
        List<Standing> standings = standingClientService.getStandingsByLeagueAndSeason(league, season);
        if (round > 0 && standings != null && !standings.isEmpty()) {
            standingsRepository.save(new StandingsEntity(id, standings));
        }
        return standings;
    }
}
