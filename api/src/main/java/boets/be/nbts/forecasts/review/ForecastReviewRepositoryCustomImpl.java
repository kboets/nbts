package boets.be.nbts.forecasts.review;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.support.PageableExecutionUtils;

import java.util.Collection;
import java.util.List;

import static org.springframework.data.mongodb.core.aggregation.Aggregation.group;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.match;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.project;

@RequiredArgsConstructor
class ForecastReviewRepositoryCustomImpl implements ForecastReviewRepositoryCustom {

    private static final String ALGORITHM = "_id.algorithm";
    private static final String LEAGUE_ID = "_id.leagueId";
    private static final String SEASON = "_id.season";
    private static final String ROUND = "_id.round";

    private final MongoTemplate mongoTemplate;

    @Override
    public Page<ForecastReview> findReviews(ReviewFilter filter, Pageable pageable) {
        Criteria criteria = Criteria.where(ALGORITHM).is(filter.algorithm());
        if (filter.leagueId() != null) {
            criteria = criteria.and(LEAGUE_ID).is(filter.leagueId());
        }
        if (filter.outcome() != null) {
            criteria = criteria.and("outcome").is(filter.outcome());
        }
        if (filter.minPoints() != null) {
            criteria = criteria.and("forecastPoints").gte(filter.minPoints());
        }
        Query query = new Query(criteria);
        List<ForecastReview> reviews = mongoTemplate.find(Query.of(query).with(pageable), ForecastReview.class);
        return PageableExecutionUtils.getPage(reviews, pageable,
                () -> mongoTemplate.count(query, ForecastReview.class));
    }

    @Override
    public List<ReviewedRound> findReviewedRounds(String algorithm) {
        Aggregation aggregation = Aggregation.newAggregation(
                match(Criteria.where(ALGORITHM).is(algorithm)),
                project().and(LEAGUE_ID).as("leagueId").and(SEASON).as("season").and(ROUND).as("round"),
                group("leagueId", "season", "round"),
                project("leagueId", "season", "round").andExclude("_id"));
        return mongoTemplate.aggregate(aggregation, ForecastReview.class, ReviewedRound.class).getMappedResults();
    }

    @Override
    public List<ForecastReview> findByRounds(String algorithm, Collection<ReviewedRound> rounds) {
        if (rounds.isEmpty()) {
            return List.of();
        }
        Criteria[] perRound = rounds.stream()
                .map(round -> Criteria.where(LEAGUE_ID).is(round.leagueId())
                        .and(SEASON).is(round.season())
                        .and(ROUND).is(round.round()))
                .toArray(Criteria[]::new);
        return mongoTemplate.find(new Query(Criteria.where(ALGORITHM).is(algorithm).orOperator(perRound)), ForecastReview.class);
    }

    @Override
    public long deleteByAlgorithm(String algorithm) {
        return mongoTemplate.remove(new Query(Criteria.where(ALGORITHM).is(algorithm)), ForecastReview.class)
                .getDeletedCount();
    }
}
