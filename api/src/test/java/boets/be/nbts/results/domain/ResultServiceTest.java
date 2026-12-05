package boets.be.nbts.results.domain;

import boets.be.nbts.config.NbtsCacheConfiguration;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.web.ResultClient;
import boets.be.nbts.results.web.RoundClient;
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
@ContextConfiguration(classes = {ResultService.class, NbtsCacheConfiguration.class})
class ResultServiceTest {

    @Autowired
    private ResultService resultService;

    @MockitoBean
    private ResultClient resultClientService;

    @MockitoBean
    private RoundClient roundClientService;

    @MockitoBean
    private CurrentRoundRepository currentRoundRepository;

    @Test
    void getResultsByLeagueAndSeason_shouldUseCacheForSameLeagueAndSeason() {
        int expectedRound = 5;
        when(roundClientService.getRoundByLeagueAndSeason(113, 2026)).thenReturn(expectedRound);
        List<Result> expectedResults = List.of(new Result(
                1494118,
                "Allsvenskan",
                "Hammarby FF",
                "Mjallby AIF",
                3,
                0,
                LocalDate.of(2026, 4, 4),
                "FT",
                true,
                false,
                expectedRound,
                true
        ));
        when(resultClientService.getResultsByLeagueAndSeason(113, 2026)).thenReturn(expectedResults);

        List<Result> firstCall = resultService.getResultsByLeagueAndSeason(113, 2026);
        List<Result> secondCall = resultService.getResultsByLeagueAndSeason(113, 2026);

        assertThat(secondCall).isEqualTo(firstCall);
        verify(resultClientService, times(1)).getResultsByLeagueAndSeason(113, 2026);
        verify(roundClientService, times(1)).getRoundByLeagueAndSeason(113, 2026);
    }

    @Test
    void getResultsByLeagueAndSeason_shouldUsePersistedCurrentRoundOfToday() {
        CurrentRoundId id = new CurrentRoundId(LocalDate.now(), 200);
        when(currentRoundRepository.findById(id)).thenReturn(Optional.of(new CurrentRoundEntity(id, 9)));
        when(resultClientService.getResultsByLeagueAndSeason(200, 2026)).thenReturn(List.of());

        resultService.getResultsByLeagueAndSeason(200, 2026);

        verify(roundClientService, never()).getRoundByLeagueAndSeason(anyInt(), anyInt());
        verify(currentRoundRepository, never()).save(any());
        verify(resultClientService).markCurrentRound(List.of(), 9);
    }

    @Test
    void getResultsByLeagueAndSeason_shouldPersistFetchedCurrentRound() {
        CurrentRoundId id = new CurrentRoundId(LocalDate.now(), 201);
        when(currentRoundRepository.findById(id)).thenReturn(Optional.empty());
        when(roundClientService.getRoundByLeagueAndSeason(201, 2026)).thenReturn(4);
        when(resultClientService.getResultsByLeagueAndSeason(201, 2026)).thenReturn(List.of());

        resultService.getResultsByLeagueAndSeason(201, 2026);

        verify(currentRoundRepository).save(new CurrentRoundEntity(id, 4));
    }

    @Test
    void getResultsByLeagueAndSeason_shouldNotPersistMissingCurrentRound() {
        when(currentRoundRepository.findById(any())).thenReturn(Optional.empty());
        when(roundClientService.getRoundByLeagueAndSeason(202, 2026)).thenReturn(0);
        when(resultClientService.getResultsByLeagueAndSeason(202, 2026)).thenReturn(List.of());

        resultService.getResultsByLeagueAndSeason(202, 2026);

        verify(currentRoundRepository, never()).save(any());
    }
}
