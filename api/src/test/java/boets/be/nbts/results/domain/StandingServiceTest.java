package boets.be.nbts.results.domain;

import boets.be.nbts.config.NbtsCacheConfiguration;
import boets.be.nbts.results.domain.models.RoundStandings;
import boets.be.nbts.results.domain.models.Standing;
import boets.be.nbts.results.web.RoundClient;
import boets.be.nbts.results.web.StandingClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig
@ContextConfiguration(classes = {StandingService.class, RoundService.class, NbtsCacheConfiguration.class})
class StandingServiceTest {

    @Autowired
    private StandingService standingService;

    @MockitoBean
    private StandingClient standingClientService;

    @MockitoBean
    private RoundClient roundClientService;

    @MockitoBean
    private CurrentRoundRepository currentRoundRepository;

    @MockitoBean
    private StandingsRepository standingsRepository;

    private static Standing standing(int leagueId, int rank) {
        return new Standing(leagueId, 2026, rank, "Hammarby FF", 363, 18, 8, 6, 0, 2, LocalDate.of(2026, 5, 1));
    }

    @Test
    void getStandingsByLeagueAndSeason_shouldUseStoredStandingsForCurrentRound() {
        when(roundClientService.getRoundByLeagueAndSeason(400, 2026)).thenReturn(8);
        List<Standing> storedStandings = List.of(standing(400, 1));
        LeagueSeasonRoundId id = new LeagueSeasonRoundId(400, 2026, 8);
        when(standingsRepository.findById(id)).thenReturn(Optional.of(new StandingsEntity(id, storedStandings)));

        List<Standing> standings = standingService.getStandingsByLeagueAndSeason(400, 2026);

        assertThat(standings).isEqualTo(storedStandings);
        verify(standingClientService, never()).getStandingsByLeagueAndSeason(anyInt(), anyInt());
        verify(standingsRepository, never()).save(any());
    }

    @Test
    void getStandingsByLeagueAndSeason_shouldFetchAndStoreStandingsWhenNotStoredForCurrentRound() {
        when(roundClientService.getRoundByLeagueAndSeason(401, 2026)).thenReturn(8);
        List<Standing> fetchedStandings = List.of(standing(401, 1));
        when(standingClientService.getStandingsByLeagueAndSeason(401, 2026)).thenReturn(fetchedStandings);

        List<Standing> standings = standingService.getStandingsByLeagueAndSeason(401, 2026);

        assertThat(standings).isEqualTo(fetchedStandings);
        verify(standingsRepository).findById(new LeagueSeasonRoundId(401, 2026, 8));
        verify(standingsRepository).save(new StandingsEntity(new LeagueSeasonRoundId(401, 2026, 8), fetchedStandings));
    }

    @Test
    void getStandingsByLeagueAndSeason_shouldNotLookUpOrStoreStandingsWithoutCurrentRound() {
        when(roundClientService.getRoundByLeagueAndSeason(402, 2026)).thenReturn(0);
        List<Standing> fetchedStandings = List.of(standing(402, 1));
        when(standingClientService.getStandingsByLeagueAndSeason(402, 2026)).thenReturn(fetchedStandings);

        List<Standing> standings = standingService.getStandingsByLeagueAndSeason(402, 2026);

        assertThat(standings).isEqualTo(fetchedStandings);
        verify(standingsRepository, never()).findById(any());
        verify(standingsRepository, never()).save(any());
    }

    @Test
    void getStandingsByLeagueAndSeason_shouldUseCacheForSameLeagueAndSeason() {
        when(roundClientService.getRoundByLeagueAndSeason(403, 2026)).thenReturn(8);
        when(standingClientService.getStandingsByLeagueAndSeason(403, 2026)).thenReturn(List.of(standing(403, 1)));

        List<Standing> firstCall = standingService.getStandingsByLeagueAndSeason(403, 2026);
        List<Standing> secondCall = standingService.getStandingsByLeagueAndSeason(403, 2026);

        assertThat(secondCall).isEqualTo(firstCall);
        verify(standingClientService, times(1)).getStandingsByLeagueAndSeason(403, 2026);
    }

    @Test
    void getStandingsByLeagueSeasonAndRound_shouldFetchAndStoreStandingsForTheGivenRound() {
        List<Standing> fetchedStandings = List.of(standing(404, 1));
        when(standingClientService.getStandingsByLeagueAndSeason(404, 2026)).thenReturn(fetchedStandings);

        List<Standing> standings = standingService.getStandingsByLeagueSeasonAndRound(404, 2026, 12);

        assertThat(standings).isEqualTo(fetchedStandings);
        verify(standingsRepository).save(new StandingsEntity(new LeagueSeasonRoundId(404, 2026, 12), fetchedStandings));
        verifyNoInteractions(roundClientService);
    }

    @Test
    void getStandingsByLeagueSeasonAndRound_shouldUseStoredStandingsOfTheGivenRound() {
        List<Standing> storedStandings = List.of(standing(405, 1));
        LeagueSeasonRoundId id = new LeagueSeasonRoundId(405, 2026, 12);
        when(standingsRepository.findById(id)).thenReturn(Optional.of(new StandingsEntity(id, storedStandings)));

        List<Standing> standings = standingService.getStandingsByLeagueSeasonAndRound(405, 2026, 12);

        assertThat(standings).isEqualTo(storedStandings);
        verify(standingClientService, never()).getStandingsByLeagueAndSeason(anyInt(), anyInt());
    }

    @Test
    void findStoredStandingsPerRound_shouldReturnAllStoredRoundsInOrderWithoutFetching() {
        when(standingsRepository.findByLeagueIdAndSeason(407, 2026)).thenReturn(List.of(
                new StandingsEntity(new LeagueSeasonRoundId(407, 2026, 11), List.of(standing(407, 3))),
                new StandingsEntity(new LeagueSeasonRoundId(407, 2026, 9), List.of(standing(407, 5)))));

        assertThat(standingService.findStoredStandingsPerRound(407, 2026)).containsExactly(
                new RoundStandings(9, List.of(standing(407, 5))),
                new RoundStandings(11, List.of(standing(407, 3))));
        verifyNoInteractions(standingClientService, roundClientService);
    }

    @Test
    void findStoredStandings_shouldReturnStoredStandingsWithoutFetching() {
        List<Standing> storedStandings = List.of(standing(406, 3));
        LeagueSeasonRoundId id = new LeagueSeasonRoundId(406, 2026, 11);
        when(standingsRepository.findById(id)).thenReturn(Optional.of(new StandingsEntity(id, storedStandings)));

        assertThat(standingService.findStoredStandings(406, 2026, 11)).contains(storedStandings);
        assertThat(standingService.findStoredStandings(406, 2026, 12)).isEmpty();
        verifyNoInteractions(standingClientService, roundClientService);
    }
}
