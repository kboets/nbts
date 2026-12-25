package boets.be.nbts.forecasts.domain;

import boets.be.nbts.results.domain.models.Result;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Selects the round of a league to forecast: the first round, from the current round of the API on, that has not
 * started yet, provided all rounds before it (from the current round on) have been played.
 * <p>
 * The current round of the API is looked up once a day, and may only move on once the next round has started.
 * So the API can still report a round that has been played completely, while the next round starts today:
 * that next round is then the round to forecast.
 */
public final class ForecastRoundSelector {

    /** Match statuses (API-Football) of a match that is not being played and has not been played. */
    private static final Set<String> NOT_STARTED_STATUSES = Set.of("TBD", "NS", "PST", "CANC");

    /** Match statuses (API-Football) of a match that has been played or will not be played (anymore). */
    private static final Set<String> PLAYED_OR_CALLED_OFF_STATUSES =
            Set.of("FT", "AET", "PEN", "AWD", "WO", "PST", "CANC", "ABD");

    private ForecastRoundSelector() {
    }

    /**
     * @param results      - all results of a league and season
     * @param currentRound - the current round according to the API, or 0 when unknown
     * @return the round to forecast, or empty when the round being played is not finished yet, the season is over,
     * or the current round is unknown
     */
    public static OptionalInt findRoundToForecast(List<Result> results, int currentRound) {
        if (currentRound <= 0 || results == null) {
            return OptionalInt.empty();
        }
        Map<Integer, List<Result>> resultsPerRound = results.stream()
                .collect(Collectors.groupingBy(Result::round));
        for (int round = currentRound; resultsPerRound.containsKey(round); round++) {
            List<Result> matches = resultsPerRound.get(round);
            if (matches.stream().noneMatch(ForecastRoundSelector::hasStarted)) {
                return OptionalInt.of(round);
            }
            if (!matches.stream().allMatch(ForecastRoundSelector::isPlayedOrCalledOff)) {
                // the round is being played: the next round is forecasted once it has been played
                return OptionalInt.empty();
            }
        }
        // every round from the current round on has been played: the season is over
        return OptionalInt.empty();
    }

    /**
     * The rounds that are in the past: rounds before the current round, and the current round itself once it has been
     * played completely. A match of such a round may still have to be played (postponed and given a new date).
     * A round without any started match is not in the past, and neither is a later round of which a match has been
     * brought forward.
     * @param results      - all results of a league and season
     * @param currentRound - the current round according to the API, or 0 when unknown: only rounds that have been
     *                     played completely are then in the past
     * @return the past rounds, in order
     */
    public static List<Integer> findPastRounds(List<Result> results, int currentRound) {
        if (results == null) {
            return List.of();
        }
        return results.stream()
                .collect(Collectors.groupingBy(Result::round, TreeMap::new, Collectors.toList()))
                .entrySet().stream()
                .filter(round -> round.getValue().stream().anyMatch(ForecastRoundSelector::hasStarted))
                .filter(round -> round.getKey() < currentRound
                        || round.getValue().stream().allMatch(ForecastRoundSelector::isPlayedOrCalledOff))
                .map(Map.Entry::getKey)
                .toList();
    }

    /**
     * @return true if the match is being played or has been played; a postponed or cancelled match has not started
     */
    public static boolean hasStarted(Result match) {
        return match.matchStatus() != null && !NOT_STARTED_STATUSES.contains(match.matchStatus());
    }

    private static boolean isPlayedOrCalledOff(Result match) {
        return match.matchStatus() != null && PLAYED_OR_CALLED_OFF_STATUSES.contains(match.matchStatus());
    }
}
