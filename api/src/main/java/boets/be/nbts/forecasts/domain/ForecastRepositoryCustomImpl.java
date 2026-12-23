package boets.be.nbts.forecasts.domain;

import boets.be.nbts.forecasts.domain.models.Forecast;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.query.Criteria;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.springframework.data.mongodb.core.aggregation.Aggregation.*;

@RequiredArgsConstructor
class ForecastRepositoryCustomImpl implements ForecastRepositoryCustom {

    private static final String DETAIL = "forecasts.forecastDetails";
    private static final String TOTAL_POINTS = DETAIL + ".totalPoints";

    private final MongoTemplate mongoTemplate;

    @Override
    public Page<Forecast> findForecastDetailsAbovePoints(int minPoints, Pageable pageable) {
        List<AggregationOperation> filter = List.of(
                unwind("forecasts"),
                unwind(DETAIL),
                match(Criteria.where(TOTAL_POINTS).gt(minPoints)));

        List<AggregationOperation> pageOps = new ArrayList<>(filter);
        pageOps.add(sort(Sort.by(Sort.Direction.DESC, TOTAL_POINTS)));
        pageOps.add(skip(pageable.getOffset()));
        pageOps.add(limit(pageable.getPageSize()));
        pageOps.add(project()
                .and("forecasts.leagueName").as("leagueName")
                .and("forecasts.countryCode").as("countryCode")
                .and("forecasts.round").as("round")
                .and(DETAIL).as("forecastDetail")
                .andExclude("_id"));

        return toPage(pageOps, filter, pageable);
    }

    @Override
    public Page<Forecast> findHighestForecastDetailPerRound(Pageable pageable) {
        // One document per detail, grouped back per stored round (_id = ForecastRound), keeping only the best detail.
        List<AggregationOperation> perRound = List.of(
                unwind("forecasts"),
                unwind(DETAIL),
                sort(Sort.by(Sort.Direction.DESC, TOTAL_POINTS)),
                group("_id")
                        .first("forecasts.leagueName").as("leagueName")
                        .first("forecasts.countryCode").as("countryCode")
                        .first("forecasts.round").as("round")
                        .first(DETAIL).as("forecastDetail")
                        .first(TOTAL_POINTS).as("totalPoints"));

        List<AggregationOperation> pageOps = new ArrayList<>(perRound);
        // secondary sort on _id keeps the order stable between pages when rounds have equal points
        pageOps.add(sort(Sort.by(Sort.Direction.DESC, "totalPoints").and(Sort.by(Sort.Direction.ASC, "_id"))));
        pageOps.add(skip(pageable.getOffset()));
        pageOps.add(limit(pageable.getPageSize()));
        pageOps.add(project("leagueName", "countryCode", "round", "forecastDetail").andExclude("_id"));

        return toPage(pageOps, perRound, pageable);
    }

    @Override
    public Page<Forecast> findNextRoundForecastDetails(LocalDate fromDate, Integer minPoints, Pageable pageable) {
        Criteria upcoming = Criteria.where(DETAIL + ".nextMatchDate").gte(fromDate);
        if (minPoints != null) {
            upcoming = upcoming.and(TOTAL_POINTS).gte(minPoints);
        }
        // Keep only the latest stored round (highest season, then highest round) of every league:
        // that is the upcoming round, as forecasts are calculated before a round starts.
        // Matches before fromDate are dropped, so a league whose latest round is already played (e.g. between
        // seasons, or before its next forecast is calculated) does not show stale forecasts.
        List<AggregationOperation> nextRounds = List.of(
                sort(Sort.by(Sort.Direction.DESC, "_id.season", "_id.round")),
                group("_id.leagueId").first("forecasts").as("forecasts"),
                unwind("forecasts"),
                unwind(DETAIL),
                match(upcoming));

        List<AggregationOperation> pageOps = new ArrayList<>(nextRounds);
        // secondary sort keeps the order stable between pages when details have equal points
        pageOps.add(sort(Sort.by(Sort.Direction.DESC, TOTAL_POINTS)
                .and(Sort.by(Sort.Direction.ASC, "_id", DETAIL + ".team"))));
        pageOps.add(skip(pageable.getOffset()));
        pageOps.add(limit(pageable.getPageSize()));
        pageOps.add(project()
                .and("forecasts.leagueName").as("leagueName")
                .and("forecasts.countryCode").as("countryCode")
                .and("forecasts.round").as("round")
                .and(DETAIL).as("forecastDetail")
                .andExclude("_id"));

        return toPage(pageOps, nextRounds, pageable);
    }

    @Override
    public List<RoundForecastDetail> findForecastDetailsWithMinPoints(int minPoints) {
        Aggregation aggregation = Aggregation.newAggregation(
                unwind("forecasts"),
                unwind(DETAIL),
                match(Criteria.where(TOTAL_POINTS).gte(minPoints)),
                project()
                        .and("_id").as("forecastRound")
                        .and("forecasts.leagueName").as("leagueName")
                        .and("forecasts.countryCode").as("countryCode")
                        .and(DETAIL).as("forecastDetail")
                        .andExclude("_id"));
        return mongoTemplate.aggregate(aggregation, ForecastEntity.class, RoundForecastDetail.class)
                .getMappedResults();
    }

    @Override
    public List<ForecastRound> findRoundsBelowPoints(int minPoints, LocalDate lastMatchBefore) {
        Aggregation aggregation = Aggregation.newAggregation(
                unwind("forecasts"),
                unwind(DETAIL),
                group("_id")
                        .max(TOTAL_POINTS).as("highestPoints")
                        .max(DETAIL + ".nextMatchDate").as("lastMatchDate"),
                match(Criteria.where("highestPoints").lt(minPoints).and("lastMatchDate").lt(lastMatchBefore)));
        return mongoTemplate.aggregate(aggregation, ForecastEntity.class, RoundRow.class)
                .getMappedResults().stream()
                .map(RoundRow::id)
                .toList();
    }

    /**
     * Run the page pipeline for the content and count the documents produced by the base pipeline for the total.
     */
    private Page<Forecast> toPage(List<AggregationOperation> pageOps, List<AggregationOperation> countBase,
                                  Pageable pageable) {
        List<Forecast> content = mongoTemplate
                .aggregate(Aggregation.newAggregation(pageOps), ForecastEntity.class, ForecastDetailRow.class)
                .getMappedResults().stream()
                .map(ForecastDetailRow::toForecast)
                .toList();

        List<AggregationOperation> countOps = new ArrayList<>(countBase);
        countOps.add(count().as("total"));
        CountResult countResult = mongoTemplate
                .aggregate(Aggregation.newAggregation(countOps), ForecastEntity.class, CountResult.class)
                .getUniqueMappedResult();
        long total = countResult == null ? 0 : countResult.total();

        return new PageImpl<>(content, pageable, total);
    }

    record ForecastDetailRow(String leagueName, String countryCode, int round, ForecastDetail forecastDetail) {
        Forecast toForecast() {
            return new Forecast(leagueName, countryCode, round, List.of(forecastDetail));
        }
    }

    record RoundRow(ForecastRound id) {
    }

    record CountResult(long total) {
    }
}
