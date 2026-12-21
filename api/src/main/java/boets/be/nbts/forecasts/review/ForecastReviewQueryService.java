package boets.be.nbts.forecasts.review;

import boets.be.nbts.forecasts.review.ForecastReviewSummary.LeagueSummary;
import boets.be.nbts.forecasts.review.ForecastReviewSummary.PointsRangeSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Reads the forecast reviews, for the API.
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

    /**
     * The reviews, most recent matches first, optionally only those of one league and/or with one outcome.
     * The sort of the given page request is replaced by {@link #REVIEW_ORDER}.
     */
    public Page<ForecastReview> getReviews(Integer leagueId, MatchOutcome outcome, Pageable pageable) {
        Pageable ordered = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), REVIEW_ORDER);
        if (leagueId != null && outcome != null) {
            return forecastReviewRepository.findByIdLeagueIdAndOutcome(leagueId, outcome, ordered);
        }
        if (leagueId != null) {
            return forecastReviewRepository.findByIdLeagueId(leagueId, ordered);
        }
        if (outcome != null) {
            return forecastReviewRepository.findByOutcome(outcome, ordered);
        }
        return forecastReviewRepository.findAll(ordered);
    }

    /**
     * How all reviewed forecasts turned out. The reviews are counted in memory: there are a few per round of each
     * league, which stays small.
     */
    public ForecastReviewSummary getSummary() {
        List<ForecastReview> reviews = forecastReviewRepository.findAll();
        return new ForecastReviewSummary(OutcomeCounts.of(reviews), perLeague(reviews), perPointsRange(reviews));
    }

    /**
     * One reviewed round of every league. With {@code back} 0 that is the most recent round of a league that has
     * reviews (which may still be in progress: its played matches are reviewed already); with 1 the reviewed round
     * before that, and so on. Rounds without reviews (no forecast with enough points) are skipped, and stepping back
     * continues into the previous season. A league with fewer reviewed rounds than that is left out.
     */
    public RoundReviews getRoundReviews(int back) {
        Map<Integer, List<ReviewedRound>> roundsPerLeague = forecastReviewRepository.findReviewedRounds().stream()
                .collect(Collectors.groupingBy(ReviewedRound::leagueId,
                        Collectors.toCollection(ArrayList::new)));
        roundsPerLeague.values().forEach(rounds -> rounds.sort(ReviewedRound.MOST_RECENT_FIRST));

        List<ReviewedRound> selected = roundsPerLeague.values().stream()
                .filter(rounds -> rounds.size() > back)
                .map(rounds -> rounds.get(back))
                .toList();
        boolean hasOlder = roundsPerLeague.values().stream().anyMatch(rounds -> rounds.size() > back + 1);

        Map<ReviewedRound, List<ForecastReview>> reviewsPerRound = forecastReviewRepository.findByRounds(selected)
                .stream()
                .collect(Collectors.groupingBy(ReviewedRound::of));
        List<RoundReviews.LeagueRound> leagues = selected.stream()
                .filter(reviewsPerRound::containsKey)
                .map(round -> leagueRound(round, reviewsPerRound.get(round)))
                .sorted(Comparator.comparing(RoundReviews.LeagueRound::leagueName,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparingInt(RoundReviews.LeagueRound::leagueId))
                .toList();
        return new RoundReviews(back, hasOlder, leagues);
    }

    private static RoundReviews.LeagueRound leagueRound(ReviewedRound round, List<ForecastReview> reviews) {
        List<ForecastReview> ordered = reviews.stream()
                .sorted(Comparator.comparingInt(ForecastReview::forecastPoints).reversed()
                        .thenComparing(ForecastReview::team))
                .toList();
        ForecastReview first = ordered.getFirst();
        return new RoundReviews.LeagueRound(round.leagueId(), first.leagueName(), first.countryCode(), round.season(),
                round.round(), OutcomeCounts.of(ordered), ordered);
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
