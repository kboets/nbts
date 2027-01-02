package boets.be.nbts.forecasts.web;

import boets.be.nbts.forecasts.domain.algorithm.ForecastAlgorithm;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.regex.Pattern;

/**
 * A new algorithm. All points are required: an algorithm without some of them cannot calculate a forecast.
 */
public record NewAlgorithmRequest(String name, MatchPoints homeMatch, MatchPoints awayMatch, NextMatchPoints nextMatch,
                                  BoosterPoints booster) {

    static final int MAX_POINTS = 1000;
    /** Letters, digits, spaces, - and _, starting with a letter or digit: the name is part of the url. */
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} _-]{0,39}");

    public record MatchPoints(Integer win, Integer draw, Integer loss) {}

    public record NextMatchPoints(Integer home, Integer away) {}

    public record BoosterPoints(Integer firstMatch, Integer secondMatch) {}

    /**
     * @throws ResponseStatusException (400) when the name or some of the points are missing or not allowed
     */
    ForecastAlgorithm toAlgorithm() {
        String trimmed = name == null ? "" : name.strip();
        if (!NAME.matcher(trimmed).matches()) {
            throw invalid("name");
        }
        if (homeMatch == null || awayMatch == null || nextMatch == null || booster == null) {
            throw invalid("points");
        }
        return new ForecastAlgorithm(trimmed,
                toMatchPoints("homeMatch", homeMatch),
                toMatchPoints("awayMatch", awayMatch),
                new ForecastAlgorithm.NextMatchPoints(
                        points("nextMatch.home", nextMatch.home(), -MAX_POINTS),
                        points("nextMatch.away", nextMatch.away(), -MAX_POINTS)),
                // added for a win and deducted for a loss, so never negative
                new ForecastAlgorithm.BoosterPoints(
                        points("booster.firstMatch", booster.firstMatch(), 0),
                        points("booster.secondMatch", booster.secondMatch(), 0)));
    }

    private static ForecastAlgorithm.MatchPoints toMatchPoints(String field, MatchPoints points) {
        return new ForecastAlgorithm.MatchPoints(
                points(field + ".win", points.win(), -MAX_POINTS),
                points(field + ".draw", points.draw(), -MAX_POINTS),
                points(field + ".loss", points.loss(), -MAX_POINTS));
    }

    private static int points(String field, Integer value, int minimum) {
        if (value == null || value < minimum || value > MAX_POINTS) {
            throw invalid(field);
        }
        return value;
    }

    private static ResponseStatusException invalid(String field) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing or invalid: " + field);
    }
}
