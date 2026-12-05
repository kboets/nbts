package boets.be.nbts.results.domain;

import boets.be.nbts.results.web.RoundClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * Current round of a league, fetched at most once a day per league and persisted in MongoDB.
 */
@Service
@RequiredArgsConstructor
class CurrentRoundService {

    private final RoundClient roundClientService;
    private final CurrentRoundRepository currentRoundRepository;

    /**
     * @return the current round, or 0 when the API knows no current round
     */
    int getCurrentRound(int leagueId, int season) {
        CurrentRoundId id = new CurrentRoundId(LocalDate.now(), leagueId);
        return currentRoundRepository.findById(id)
                .map(CurrentRoundEntity::round)
                .orElseGet(() -> {
                    int round = roundClientService.getRoundByLeagueAndSeason(leagueId, season);
                    if (round > 0) {
                        currentRoundRepository.save(new CurrentRoundEntity(id, round));
                    }
                    return round;
                });
    }
}
