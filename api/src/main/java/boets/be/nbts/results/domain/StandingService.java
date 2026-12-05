package boets.be.nbts.results.domain;

import boets.be.nbts.results.domain.models.Standing;
import boets.be.nbts.results.web.StandingClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class StandingService {

    private final StandingClient standingClientService;
    private final CurrentRoundService currentRoundService;
    private final StandingsRepository standingsRepository;

    @Cacheable(value = "standings", key = "#league + ':' + #season")
    public List<Standing> getStandingsByLeagueAndSeason(int league, int season) {
        // get the current round (persisted per day and league)
        int currentRound = currentRoundService.getCurrentRound(league, season);
        LeagueSeasonRoundId id = new LeagueSeasonRoundId(league, season, currentRound);

        // standings already persisted for this league, season and current round
        if (currentRound > 0) {
            var storedStandings = standingsRepository.findById(id);
            if (storedStandings.isPresent()) {
                log.debug("Using stored standings for league {}, season {} and round {}", league, season, currentRound);
                return storedStandings.get().standings();
            }
        }

        log.debug("Fetching standings for league {} and season {}", league, season);
        List<Standing> standings = standingClientService.getStandingsByLeagueAndSeason(league, season);
        if (currentRound > 0 && standings != null && !standings.isEmpty()) {
            standingsRepository.save(new StandingsEntity(id, standings));
        }
        return standings;
    }
}
