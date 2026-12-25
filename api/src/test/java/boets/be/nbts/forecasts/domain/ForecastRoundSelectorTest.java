package boets.be.nbts.forecasts.domain;

import boets.be.nbts.results.domain.models.Result;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ForecastRoundSelectorTest {

    @Test
    void selectsTheCurrentRoundWhenItHasNotStarted() {
        List<Result> results = List.of(
                match(1, 10, "FT"), match(2, 10, "FT"),
                match(3, 11, "NS"), match(4, 11, "NS"),
                match(5, 12, "NS"));

        assertThat(ForecastRoundSelector.findRoundToForecast(results, 11)).hasValue(11);
    }

    @Test
    void selectsTheNextRoundWhenTheCurrentRoundHasBeenPlayed() {
        // the API still reports round 10 (looked up once a day), while round 10 is over and round 11 starts today
        List<Result> results = List.of(
                match(1, 10, "FT"), match(2, 10, "AET"),
                match(3, 11, "NS"), match(4, 11, "NS"));

        assertThat(ForecastRoundSelector.findRoundToForecast(results, 10)).hasValue(11);
    }

    @Test
    void countsPostponedAndCancelledMatchesOfAPlayedRoundAsDone() {
        List<Result> results = List.of(
                match(1, 10, "FT"), match(2, 10, "PST"), match(3, 10, "CANC"),
                match(4, 11, "NS"));

        assertThat(ForecastRoundSelector.findRoundToForecast(results, 10)).hasValue(11);
    }

    @Test
    void skipsSeveralPlayedRounds() {
        List<Result> results = List.of(
                match(1, 10, "FT"),
                match(2, 11, "FT"),
                match(3, 12, "NS"));

        assertThat(ForecastRoundSelector.findRoundToForecast(results, 10)).hasValue(12);
    }

    @Test
    void selectsNothingWhileTheCurrentRoundIsBeingPlayed() {
        List<Result> playing = List.of(match(1, 10, "FT"), match(2, 10, "2H"), match(3, 11, "NS"));
        List<Result> partlyPlayed = List.of(match(1, 10, "FT"), match(2, 10, "NS"), match(3, 11, "NS"));

        assertThat(ForecastRoundSelector.findRoundToForecast(playing, 10)).isEmpty();
        assertThat(ForecastRoundSelector.findRoundToForecast(partlyPlayed, 10)).isEmpty();
    }

    @Test
    void selectsNothingWhenTheSeasonIsOver() {
        List<Result> results = List.of(match(1, 33, "FT"), match(2, 34, "FT"));

        assertThat(ForecastRoundSelector.findRoundToForecast(results, 34)).isEmpty();
    }

    @Test
    void selectsNothingWithoutACurrentRound() {
        assertThat(ForecastRoundSelector.findRoundToForecast(List.of(match(1, 1, "NS")), 0)).isEmpty();
        assertThat(ForecastRoundSelector.findRoundToForecast(null, 5)).isEmpty();
    }

    @Test
    void doesNotLookAtRoundsBeforeTheCurrentRound() {
        // a postponed match of round 3, rescheduled and not played yet, does not hold back round 11
        List<Result> results = List.of(match(1, 3, "NS"), match(2, 10, "FT"), match(3, 11, "NS"));

        assertThat(ForecastRoundSelector.findRoundToForecast(results, 10)).hasValue(11);
    }

    @Test
    void findsThePastRounds() {
        List<Result> results = List.of(
                match(1, 9, "FT"), match(2, 9, "NS"), // the second match was postponed and has a new date
                match(3, 10, "FT"), match(4, 10, "PST"),
                match(5, 11, "CANC"),
                match(6, 12, "FT"), match(7, 12, "NS"),
                match(8, 13, "NS"),
                match(9, 20, "FT"), match(10, 20, "NS")); // brought forward

        assertThat(ForecastRoundSelector.findPastRounds(results, 12)).containsExactly(9, 10);
        // without a current round: only the rounds played completely
        assertThat(ForecastRoundSelector.findPastRounds(results, 0)).containsExactly(10);
        assertThat(ForecastRoundSelector.findPastRounds(null, 12)).isEmpty();
    }

    @Test
    void theCurrentRoundIsInThePastOnceItHasBeenPlayed() {
        assertThat(ForecastRoundSelector.findPastRounds(List.of(match(1, 10, "FT"), match(2, 10, "FT")), 10))
                .containsExactly(10);
    }

    private static Result match(int id, int round, String status) {
        return new Result(id, "League", "Home " + id, "Away " + id, null, null,
                LocalDate.of(2026, 1, 1).plusDays(round), status, false, false, round, false);
    }
}
