package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.models.ForecastRound;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

public interface ForecastRepositoryCustom {

    /**
     * Find all forecast details of the algorithm with total points strictly above the given threshold, across all
     * stored rounds, ordered by total points descending.
     */
    Page<RoundForecastDetail> findForecastDetailsAbovePoints(String algorithm, int minPoints, Pageable pageable);

    /**
     * For every stored round (league, round, season) of the algorithm, find the forecast detail with the highest total points,
     * ordered by those points descending.
     */
    Page<RoundForecastDetail> findHighestForecastDetailPerRound(String algorithm, Pageable pageable);

    /**
     * Find all forecast details of the algorithm of the next round of every league (its latest stored round: highest season, then
     * highest round) with a next match on or after {@code fromDate} and, when {@code minPoints} is given, at least
     * that many total points, ordered by total points descending.
     */
    Page<RoundForecastDetail> findNextRoundForecastDetails(String algorithm, LocalDate fromDate, Integer minPoints,
                                                           Pageable pageable);

    /**
     * Find all forecast details with at least the given total points, across all stored rounds and all algorithms,
     * each with the round and algorithm it belongs to.
     */
    List<RoundForecastDetail> findForecastDetailsWithMinPoints(int minPoints);

    /**
     * Find the stored rounds of the algorithm of which no forecast has at least the given total points, and of which the last match
     * was before the given date.
     */
    List<ForecastRound> findRoundsBelowPoints(String algorithm, int minPoints, LocalDate lastMatchBefore);

    /**
     * Delete all forecasts of the algorithm.
     * @return the number of rounds deleted
     */
    long deleteByAlgorithm(String algorithm);
}
