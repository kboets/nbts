package boets.be.nbts.forecasts.web;

import boets.be.nbts.forecasts.domain.ForecastService;
import boets.be.nbts.forecasts.domain.algorithm.AlgorithmExistsException;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithmDeletionService;
import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithmService;
import boets.be.nbts.forecasts.domain.algorithm.LastAlgorithmException;
import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.ingestion.MissingForecastService;
import boets.be.nbts.forecasts.ingestion.MissingForecasts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@WebMvcTest(ForecastController.class)
@AutoConfigureRestTestClient
class ForecastControllerTest {

    @Autowired
    private RestTestClient restTestClient;

    @MockitoBean
    private ForecastService forecastService;

    @MockitoBean
    private MissingForecastService missingForecastService;

    @MockitoBean
    private ForecastAlgorithmService forecastAlgorithmService;

    @MockitoBean
    private ForecastAlgorithmDeletionService forecastAlgorithmDeletionService;

    @BeforeEach
    void useTheInitialAlgorithmByDefault() {
        when(forecastAlgorithmService.nameOrDefault(any())).thenAnswer(call ->
                call.getArgument(0) == null ? "initial" : call.getArgument(0));
    }

    @Test
    void returnsTheNamesOfTheAlgorithms() {
        ForecastAlgorithm initial = ForecastAlgorithm.initial();
        when(forecastAlgorithmService.getAlgorithms()).thenReturn(List.of(
                new ForecastAlgorithm("form", initial.homeMatch(), initial.awayMatch(), initial.nextMatch(), initial.booster()),
                initial));

        restTestClient.get().uri("/api/forecasts/algorithms")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json("[\"form\", \"initial\"]");
    }

    @Test
    void returnsThePointsOfAnAlgorithm() {
        when(forecastAlgorithmService.getAlgorithm("initial")).thenReturn(Optional.of(ForecastAlgorithm.initial()));

        restTestClient.get().uri("/api/forecasts/algorithms/initial")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json("""
                        {
                          "name": "initial",
                          "homeMatch": {"win": 20, "draw": 5, "loss": -10},
                          "awayMatch": {"win": 30, "draw": 10, "loss": -5},
                          "nextMatch": {"home": 10, "away": -10},
                          "booster": {"firstMatch": 20, "secondMatch": 10}
                        }
                        """);
    }

    @Test
    void doesNotFindAnUnknownAlgorithm() {
        when(forecastAlgorithmService.getAlgorithm("unknown")).thenReturn(Optional.empty());

        restTestClient.get().uri("/api/forecasts/algorithms/unknown").exchange().expectStatus().isNotFound();
    }

    private static final String NEW_ALGORITHM = """
            {
              "name": " form ",
              "homeMatch": {"win": 20, "draw": 5, "loss": -10},
              "awayMatch": {"win": 30, "draw": 10, "loss": -5},
              "nextMatch": {"home": 10, "away": -10},
              "booster": {"firstMatch": 20, "secondMatch": 0}
            }
            """;

    private RestTestClient.ResponseSpec add(String algorithm) {
        return restTestClient.post().uri("/api/forecasts/algorithms").contentType(MediaType.APPLICATION_JSON)
                .body(algorithm).exchange();
    }

    @Test
    void addsAnAlgorithmUnlessItExists() {
        ForecastAlgorithm initial = ForecastAlgorithm.initial();
        ForecastAlgorithm form = new ForecastAlgorithm("form", initial.homeMatch(), initial.awayMatch(),
                initial.nextMatch(), new ForecastAlgorithm.BoosterPoints(20, 0));
        when(forecastAlgorithmService.addAlgorithm(form)).thenReturn(form).thenThrow(new AlgorithmExistsException("form"));

        add(NEW_ALGORITHM).expectStatus().isCreated().expectBody().jsonPath("$.name").isEqualTo("form");
        add(NEW_ALGORITHM).expectStatus().isEqualTo(409);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "\" form \"        | \" \"",
            "\" form \"        | \"a/b\"",
            "\" form \"        | null",
            "\"draw\": 5,      | ''",
            "\"win\": 20       | \"win\": null",
            "\"win\": 20       | \"win\": 1001",
            "\"firstMatch\": 20 | \"firstMatch\": -1",
            "\"nextMatch\"     | \"other\""
    })
    void refusesAnIncompleteOrInvalidAlgorithm(String valid, String invalid) {
        String algorithm = NEW_ALGORITHM.replace(valid, invalid);

        add(algorithm).expectStatus().isBadRequest();
        verify(forecastAlgorithmService, never()).addAlgorithm(any());
    }

    @Test
    void deletesAnAlgorithmUnlessItIsUnknownOrTheOnlyOne() {
        when(forecastAlgorithmDeletionService.deleteAlgorithm("form")).thenReturn(true);
        when(forecastAlgorithmDeletionService.deleteAlgorithm("unknown")).thenReturn(false);
        when(forecastAlgorithmDeletionService.deleteAlgorithm("initial")).thenThrow(new LastAlgorithmException("initial"));

        restTestClient.delete().uri("/api/forecasts/algorithms/form").exchange().expectStatus().isNoContent();
        restTestClient.delete().uri("/api/forecasts/algorithms/unknown").exchange().expectStatus().isNotFound();
        restTestClient.delete().uri("/api/forecasts/algorithms/initial").exchange().expectStatus().isEqualTo(409);
    }

    @Test
    void calculatesTheMissingForecastsOnlyOnPost() {
        when(missingForecastService.calculateMissingForecasts()).thenReturn(List.of(
                new MissingForecasts(113, "Allsvenskan", 2026, List.of(8, 9), List.of(1), null)));

        restTestClient.get().uri("/api/forecasts/missing").exchange().expectStatus().is4xxClientError();
        verifyNoInteractions(missingForecastService);

        restTestClient.post().uri("/api/forecasts/missing")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].leagueId").isEqualTo(113)
                .jsonPath("$[0].calculatedRounds[1]").isEqualTo(9)
                .jsonPath("$[0].skippedRounds[0]").isEqualTo(1);
    }

    @Test
    void returnsOneCombinedHtmlStringInForecastDetail() {
        String html = "<h3>Berekening thuiswedstrijden</h3><h3>Berekening uitwedstrijden</h3>"
                + "<p>Volgende wedstrijd is thuis</p><h3>Eind score</h3><p>10 + 20 + 10 = <b>40</b></p>";
        ForecastDetail detail = new ForecastDetail(LocalDate.of(2026, 8, 16), "Team A", "Team A",
                "Team B", 30, 10, 40, null, 40, html, 501, 2, 15);
        when(forecastService.getForecasts("initial", 113, 17, 2026))
                .thenReturn(List.of(new Forecast("Allsvenskan", "SE", 17, List.of(detail))));

        restTestClient.get().uri("/api/forecasts/{leagueId}/{round}/{season}", 113, 17, 2026)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType(MediaType.APPLICATION_JSON_VALUE)
                .expectBody()
                .jsonPath("$[0].forecastDetails[0].totalOwnPoints").isEqualTo(40)
                .jsonPath("$[0].forecastDetails[0].totalPoints").isEqualTo(40)
                .jsonPath("$[0].forecastDetails[0].calculationHtml").isEqualTo(html)
                .jsonPath("$[0].forecastDetails[0].teamRank").isEqualTo(2)
                .jsonPath("$[0].forecastDetails[0].opponentRank").isEqualTo(15)
                .jsonPath("$[0].forecastDetails[0].homeMatchHtml").doesNotExist()
                .jsonPath("$[0].forecastDetails[0].awayMatchHtml").doesNotExist()
                .jsonPath("$[0].forecastDetails[0].nextMatchHtml").doesNotExist()
                .jsonPath("$[0].forecastDetails[0].finalScoreHtml").doesNotExist();
    }

    @Test
    void returnsTopForecastsPaginated() {
        ForecastDetail detail = new ForecastDetail(LocalDate.of(2026, 8, 16), "Team A", "Team A",
                "Team B", 30, 10, 140, 20, 120, "<p></p>");
        Forecast forecast = new Forecast("Allsvenskan", "SE", 17, List.of(detail));
        when(forecastService.getTopForecasts("initial", PageRequest.of(1, 5)))
                .thenReturn(new PageImpl<>(List.of(forecast), PageRequest.of(1, 5), 6));

        restTestClient.get().uri("/api/forecasts/top?page=1&size=5")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[0].leagueName").isEqualTo("Allsvenskan")
                .jsonPath("$.content[0].forecastDetails[0].totalPoints").isEqualTo(120)
                .jsonPath("$.page.number").isEqualTo(1)
                .jsonPath("$.page.size").isEqualTo(5)
                .jsonPath("$.page.totalElements").isEqualTo(6)
                .jsonPath("$.page.totalPages").isEqualTo(2);
    }

    @Test
    void returnsNextRoundForecastsPaginated() {
        ForecastDetail detail = new ForecastDetail(LocalDate.of(2026, 8, 16), "Team A", "Team A",
                "Team B", 30, 10, 90, 20, 70, "<p></p>");
        Forecast forecast = new Forecast("Allsvenskan", "SE", 18, List.of(detail));
        when(forecastService.getNextRoundForecasts("initial", null, PageRequest.of(2, 10)))
                .thenReturn(new PageImpl<>(List.of(forecast), PageRequest.of(2, 10), 21));

        restTestClient.get().uri("/api/forecasts/next?page=2&size=10")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[0].round").isEqualTo(18)
                .jsonPath("$.content[0].forecastDetails[0].team").isEqualTo("Team A")
                .jsonPath("$.page.number").isEqualTo(2)
                .jsonPath("$.page.totalElements").isEqualTo(21)
                .jsonPath("$.page.totalPages").isEqualTo(3);
    }

    @Test
    void passesMinimumPointsForNextRoundForecasts() {
        when(forecastService.getNextRoundForecasts("initial", 100, PageRequest.of(0, 5)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 5), 0));

        restTestClient.get().uri("/api/forecasts/next?page=0&size=5&minPoints=100")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.page.totalElements").isEqualTo(0);
    }

    @Test
    void returnsHighestForecastPerRoundPaginated() {
        ForecastDetail detail = new ForecastDetail(LocalDate.of(2026, 8, 16), "Team A", "Team A",
                "Team B", 30, 10, 90, 20, 70, "<p></p>");
        Forecast forecast = new Forecast("Allsvenskan", "SE", 17, List.of(detail));
        when(forecastService.getHighestForecastPerRound("initial", PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(forecast), PageRequest.of(0, 20), 1));

        restTestClient.get().uri("/api/forecasts/top-per-round")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[0].round").isEqualTo(17)
                .jsonPath("$.content[0].forecastDetails[0].totalPoints").isEqualTo(70)
                .jsonPath("$.page.number").isEqualTo(0)
                .jsonPath("$.page.size").isEqualTo(20)
                .jsonPath("$.page.totalElements").isEqualTo(1);
    }
}
