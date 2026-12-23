package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

public interface ForecastRepositoryCustom {

    /**
     * Find all forecast details with total points strictly above the given threshold, across all stored rounds,
     * ordered by total points descending. Each returned {@link Forecast} contains exactly one forecast detail.
     */
    Page<Forecast> findForecastDetailsAbovePoints(int minPoints, Pageable pageable);

    /**
     * For every stored round (league, round, season), find the forecast detail with the highest total points,
     * ordered by those points descending. Each returned {@link Forecast} contains exactly one forecast detail.
     */
    Page<Forecast> findHighestForecastDetailPerRound(Pageable pageable);

    /**
     * Find all forecast details of the next round of every league (its latest stored round: highest season, then
     * highest round) with a next match on or after {@code fromDate} and, when {@code minPoints} is given, at least
     * that many total points, ordered by total points descending.
     * Each returned {@link Forecast} contains exactly one forecast detail.
     */
    Page<Forecast> findNextRoundForecastDetails(LocalDate fromDate, Integer minPoints, Pageable pageable);

    /**
     * Find all forecast details with at least the given total points, across all stored rounds, each with the round
     * it belongs to.
     */
    List<RoundForecastDetail> findForecastDetailsWithMinPoints(int minPoints);

    /**
     * Find the stored rounds of which no forecast has at least the given total points, and of which the last match
     * was before the given date.
     */
    List<ForecastRound> findRoundsBelowPoints(int minPoints, LocalDate lastMatchBefore);
}
