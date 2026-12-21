package boets.be.nbts.forecasts.review;

import java.util.List;

/**
 * How the reviewed forecasts turned out: in total, per league and per range of forecast points.
 *
 * @param total          - all reviews
 * @param perLeague      - per league (all seasons together), ordered by league name
 * @param perPointsRange - per range of forecast points, from the lowest range up; only ranges with reviews
 */
public record ForecastReviewSummary(OutcomeCounts total, List<LeagueSummary> perLeague,
                                    List<PointsRangeSummary> perPointsRange) {

    public record LeagueSummary(int leagueId, String leagueName, String countryCode, OutcomeCounts counts) {
    }

    /**
     * @param minPoints - the lowest forecast points of the range (inclusive)
     * @param maxPoints - the highest forecast points of the range (inclusive), or null for the open-ended last range
     */
    public record PointsRangeSummary(int minPoints, Integer maxPoints, OutcomeCounts counts) {
    }
}
