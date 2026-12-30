package boets.be.nbts.forecasts.review;

import boets.be.nbts.forecasts.domain.ForecastRepository;
import boets.be.nbts.forecasts.domain.MissingRanks;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.forecasts.review.ForecastReviewSummary.LeagueSummary;
import boets.be.nbts.forecasts.review.ForecastReviewSummary.PointsRangeSummary;
import boets.be.nbts.results.ResultForecastApi;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Reads the forecast reviews, for the API. Ranks missing in a stored review are looked up in the stored standings.
 */
@Service
@RequiredArgsConstructor
public class ForecastReviewQueryService {

    /** The width of a range of forecast points in the summary. */
    static final int POINTS_RANGE_WIDTH = 20;
    /** The lowest forecast points of the open-ended last range in the summary. */
    static final int LAST_POINTS_RANGE_FROM = 240;

    /** Most recent matches first; within a day by league, round and team, so the order is stable between pages. */
    static final Sort REVIEW_ORDER = Sort.by(Sort.Order.desc("matchDate"), Sort.Order.asc("leagueName"),
            Sort.Order.asc("id.round"), Sort.Order.asc("id.team"));

    private final ForecastReviewRepository forecastReviewRepository;
    private final ForecastRepository forecastRepository;
    private final ResultForecastApi resultForecastApi;

    /**
     * The reviews that match the filter, most recent matches first.
     * The sort of the given page request is replaced by {@link #REVIEW_ORDER}.
     */
    public Page<ForecastReview> getReviews(ReviewFilter filter, Pageable pageable) {
        MissingRanks missingRanks = new MissingRanks(resultForecastApi);
        return forecastReviewRepository.findReviews(filter,
                        PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), REVIEW_ORDER))
                .map(review -> withRanks(review, missingRanks));
    }

    private static ForecastReview withRanks(ForecastReview review, MissingRanks missingRanks) {
        ForecastRound round = new ForecastRound(review.id().algorithm(), review.id().round(), review.id().leagueId(),
                review.id().season());
        return review.withRanks(missingRanks.rank(round, review.team(), review.teamRank()),
                missingRanks.rank(round, review.opponent(), review.opponentRank()));
    }

    /**
     * How the reviewed forecasts of an algorithm turned out: all of them, or only those of forecasts with at least {@code minPoints}
     * points. The reviews are counted in memory: there are a few per round of each league, which stays small.
     */
    public ForecastReviewSummary getSummary(String algorithm, Integer minPoints) {
        List<ForecastReview> reviews = forecastReviewRepository.findAll().stream()
                .filter(review -> review.id().algorithm().equals(algorithm))
                .filter(review -> minPoints == null || review.forecastPoints() >= minPoints)
                .toList();
        return new ForecastReviewSummary(OutcomeCounts.of(reviews), perLeague(reviews), perPointsRange(reviews));
    }

    /**
     * One reviewed round of an algorithm of every league. With {@code back} 0 that is the most recent round of a league that has
     * reviews (which may still be in progress: its played matches are reviewed already); with 1 the reviewed round
     * before that, and so on. Rounds without reviews (no forecast with enough points) are skipped, and stepping back
     * continues into the previous season. The skipped rounds are listed with the reviewed round before them.
     * A league with fewer reviewed rounds than that is left out.
     */
    public RoundReviews getRoundReviews(String algorithm, int back) {
        Map<Integer, List<ReviewedRound>> roundsPerLeague = forecastReviewRepository.findReviewedRounds(algorithm).stream()
                .collect(Collectors.groupingBy(ReviewedRound::leagueId,
                        Collectors.toCollection(ArrayList::new)));
        roundsPerLeague.values().forEach(rounds -> rounds.sort(ReviewedRound.MOST_RECENT_FIRST));

        List<ReviewedRound> selected = roundsPerLeague.values().stream()
                .filter(rounds -> rounds.size() > back)
                .map(rounds -> rounds.get(back))
                .toList();
        boolean hasOlder = roundsPerLeague.values().stream().anyMatch(rounds -> rounds.size() > back + 1);

        MissingRanks missingRanks = new MissingRanks(resultForecastApi);
        Map<ReviewedRound, List<ForecastReview>> reviewsPerRound = forecastReviewRepository.findByRounds(algorithm, selected)
                .stream()
                .map(review -> withRanks(review, missingRanks))
                .collect(Collectors.groupingBy(ReviewedRound::of));
        List<ReviewedRound> roundsToSkip = selected.isEmpty() ? List.of() : forecastRepository
                .findRoundsBelowPoints(algorithm, ForecastReviewService.REVIEW_MIN_POINTS, LocalDate.now()).stream()
                .map(round -> new ReviewedRound(round.leagueId(), round.season(), round.round()))
                .toList();
        List<RoundReviews.LeagueRound> leagues = selected.stream()
                .filter(reviewsPerRound::containsKey)
                .map(round -> leagueRound(round, reviewsPerRound.get(round),
                        skippedAfter(round, back == 0 ? null : roundsPerLeague.get(round.leagueId()).get(back - 1),
                                roundsToSkip)))
                .sorted(Comparator.comparing(RoundReviews.LeagueRound::leagueName,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparingInt(RoundReviews.LeagueRound::leagueId))
                .toList();
        return new RoundReviews(back, hasOlder, leagues);
    }

    /**
     * The rounds to skip of the same league after {@code round} and before {@code next} (null when there is no newer
     * reviewed round), oldest first.
     */
    private static List<RoundReviews.SkippedRound> skippedAfter(ReviewedRound round, ReviewedRound next,
                                                                List<ReviewedRound> roundsToSkip) {
        Comparator<ReviewedRound> oldestFirst = ReviewedRound.MOST_RECENT_FIRST.reversed();
        return roundsToSkip.stream()
                .filter(skipped -> skipped.leagueId() == round.leagueId())
                .filter(skipped -> oldestFirst.compare(skipped, round) > 0)
                .filter(skipped -> next == null || oldestFirst.compare(skipped, next) < 0)
                .sorted(oldestFirst)
                .map(skipped -> new RoundReviews.SkippedRound(skipped.season(), skipped.round()))
                .toList();
    }

    private static RoundReviews.LeagueRound leagueRound(ReviewedRound round, List<ForecastReview> reviews,
                                                        List<RoundReviews.SkippedRound> skippedRounds) {
        List<ForecastReview> ordered = reviews.stream()
                .sorted(Comparator.comparingInt(ForecastReview::forecastPoints).reversed()
                        .thenComparing(ForecastReview::team))
                .toList();
        ForecastReview first = ordered.getFirst();
        return new RoundReviews.LeagueRound(round.leagueId(), first.leagueName(), first.countryCode(), round.season(),
                round.round(), OutcomeCounts.of(ordered), ordered, skippedRounds);
    }

    private static List<LeagueSummary> perLeague(List<ForecastReview> reviews) {
        return reviews.stream()
                .collect(Collectors.groupingBy(review -> review.id().leagueId()))
                .values().stream()
                .map(league -> {
                    // the name of the most recent review: a league may have been renamed between seasons
                    ForecastReview latest = league.stream()
                            .max(Comparator.comparing(ForecastReview::matchDate,
                                    Comparator.nullsFirst(Comparator.naturalOrder())))
                            .orElseThrow();
                    return new LeagueSummary(latest.id().leagueId(), latest.leagueName(), latest.countryCode(),
                            OutcomeCounts.of(league));
                })
                .sorted(Comparator.comparing(LeagueSummary::leagueName, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(LeagueSummary::leagueId))
                .toList();
    }

    private static List<PointsRangeSummary> perPointsRange(List<ForecastReview> reviews) {
        Map<Integer, List<ForecastReview>> perRangeStart = reviews.stream()
                .collect(Collectors.groupingBy(review -> rangeStart(review.forecastPoints()), TreeMap::new,
                        Collectors.toList()));
        return perRangeStart.entrySet().stream()
                .map(range -> new PointsRangeSummary(range.getKey(),
                        range.getKey() >= LAST_POINTS_RANGE_FROM ? null : range.getKey() + POINTS_RANGE_WIDTH - 1,
                        OutcomeCounts.of(range.getValue())))
                .toList();
    }

    static int rangeStart(int points) {
        if (points >= LAST_POINTS_RANGE_FROM) {
            return LAST_POINTS_RANGE_FROM;
        }
        int offset = points - ForecastReviewService.REVIEW_MIN_POINTS;
        return ForecastReviewService.REVIEW_MIN_POINTS + Math.floorDiv(offset, POINTS_RANGE_WIDTH) * POINTS_RANGE_WIDTH;
    }
}
