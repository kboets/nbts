package boets.be.nbts.forecasts.review;

import boets.be.nbts.forecasts.domain.ForecastRepository;
import boets.be.nbts.forecasts.domain.RoundForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastDetail;
import boets.be.nbts.forecasts.domain.models.ForecastRound;
import boets.be.nbts.results.ResultForecastApi;
import boets.be.nbts.results.domain.models.Result;
import boets.be.nbts.results.domain.models.Standing;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Reviews forecasts: compares the forecast of a team with the actual result of its match, once that match has been
 * played. Only forecasts with at least {@value #REVIEW_MIN_POINTS} total points are reviewed, and each only once.
 * <ul>
 *     <li>a finished match is reviewed, however long ago it was played: success when the team won, fail on a draw or
 *     a loss;</li>
 *     <li>a cancelled or abandoned match is reviewed as not played: neither a success nor a fail;</li>
 *     <li>any other match (not started, postponed, being played) is reviewed later, unless its date is more than the
 *     configured maximum age ago: it is then reviewed as not played, so it is not checked anymore (a match postponed
 *     without a new date would otherwise keep its league's results being retrieved on every run).</li>
 * </ul>
 */
@Slf4j
@Service
public class ForecastReviewService {

    /** Only forecasts with at least this many total points (own points minus the opponent's points) are reviewed. */
    public static final int REVIEW_MIN_POINTS = 160;

    /** Match statuses (API-Football) of a match that has been played, or decided: its winner is known. */
    private static final Set<String> PLAYED_STATUSES = Set.of("FT", "AET", "PEN", "AWD", "WO");
    /** Match statuses (API-Football) of a match that will not be played (anymore). */
    private static final Set<String> NOT_PLAYED_STATUSES = Set.of("CANC", "ABD");

    private final ForecastRepository forecastRepository;
    private final ForecastReviewRepository forecastReviewRepository;
    private final ResultForecastApi resultForecastApi;
    private final Clock clock;
    private final Duration maxAge;

    @Autowired
    public ForecastReviewService(ForecastRepository forecastRepository, ForecastReviewRepository forecastReviewRepository,
                                 ResultForecastApi resultForecastApi,
                                 @Value("${nbts.forecasts.review.max-age:30d}") String maxAge) {
        this(forecastRepository, forecastReviewRepository, resultForecastApi, Clock.systemDefaultZone(),
                DurationStyle.detectAndParse(maxAge));
    }

    ForecastReviewService(ForecastRepository forecastRepository, ForecastReviewRepository forecastReviewRepository,
                          ResultForecastApi resultForecastApi, Clock clock, Duration maxAge) {
        this.forecastRepository = forecastRepository;
        this.forecastReviewRepository = forecastReviewRepository;
        this.resultForecastApi = resultForecastApi;
        this.clock = clock;
        this.maxAge = maxAge;
    }

    /**
     * Review every forecast with at least {@value #REVIEW_MIN_POINTS} total points that is not reviewed yet and whose
     * match has been played, will not be played anymore, or is still not played more than the configured maximum age
     * after its date.
     * A league whose results cannot be retrieved (e.g. API limit reached) is skipped; its forecasts are reviewed later.
     * @return the reviews created
     */
    public List<ForecastReview> reviewForecasts() {
        LocalDate oldestMatchDate = LocalDate.now(clock).minusDays(maxAge.toDays());
        Map<LeagueSeason, List<RoundForecastDetail>> toReviewPerLeague = forecastRepository
                .findForecastDetailsWithMinPoints(REVIEW_MIN_POINTS).stream()
                .filter(detail -> !forecastReviewRepository.existsById(reviewId(detail)))
                .collect(Collectors.groupingBy(detail -> LeagueSeason.of(detail.forecastRound()),
                        LinkedHashMap::new, Collectors.toList()));
        log.info("[REVIEWS] {} forecast(s) of {} league(s) to review",
                toReviewPerLeague.values().stream().mapToInt(List::size).sum(), toReviewPerLeague.size());

        List<ForecastReview> reviews = new ArrayList<>();
        toReviewPerLeague.forEach((leagueSeason, details) -> {
            try {
                reviews.addAll(reviewLeague(leagueSeason, details, oldestMatchDate));
            } catch (RuntimeException e) {
                log.warn("[REVIEWS] Skipping the reviews of league {} season {} in this run: {}",
                        leagueSeason.leagueId(), leagueSeason.season(), e.toString());
            }
        });
        log.info("[REVIEWS] {} forecast(s) reviewed", reviews.size());
        return reviews;
    }

    private List<ForecastReview> reviewLeague(LeagueSeason leagueSeason, List<RoundForecastDetail> details,
                                              LocalDate oldestMatchDate) {
        List<Result> results = resultForecastApi.getResultsForForecasting(leagueSeason.leagueId(), leagueSeason.season());
        Map<Integer, List<Standing>> standingsPerRound = new HashMap<>();
        List<ForecastReview> reviews = new ArrayList<>();
        for (RoundForecastDetail detail : details) {
            Optional<Result> found = findMatch(results, detail);
            Optional<ForecastReview> review;
            if (found.isEmpty()) {
                review = reviewWithoutMatch(detail, oldestMatchDate, standingsPerRound, leagueSeason);
            } else if (isReviewable(found.get())) {
                Result match = found.get();
                review = Optional.of(review(detail, match, outcome(match, isHomeIn(match, detail)),
                        standings(standingsPerRound, leagueSeason, detail)));
            } else if (isBefore(matchDateOf(found.get(), detail), oldestMatchDate)) {
                log.info("[REVIEWS] Match of {} against {} in round {} of {} still not played ({}) after {} days: reviewed as not played",
                        detail.forecastDetail().team(), detail.forecastDetail().opponent(),
                        detail.forecastRound().round(), detail.leagueName(), found.get().matchStatus(), maxAge.toDays());
                review = Optional.of(review(detail, found.get(), MatchOutcome.NOT_PLAYED,
                        standings(standingsPerRound, leagueSeason, detail)));
            } else {
                // not played yet: reviewed in a later run
                review = Optional.empty();
            }
            review.ifPresent(created -> {
                forecastReviewRepository.save(created);
                reviews.add(created);
            });
        }
        return reviews;
    }

    /**
     * A forecast whose match cannot be found is checked again in later runs, until its date is more than the
     * configured maximum age ago: it is then reviewed as not played, without match.
     */
    private Optional<ForecastReview> reviewWithoutMatch(RoundForecastDetail roundDetail, LocalDate oldestMatchDate,
                                                        Map<Integer, List<Standing>> standingsPerRound,
                                                        LeagueSeason leagueSeason) {
        ForecastDetail detail = roundDetail.forecastDetail();
        if (!isBefore(detail.nextMatchDate(), oldestMatchDate)) {
            log.warn("[REVIEWS] No match found for the forecast of {} against {} in round {} of {}",
                    detail.team(), detail.opponent(), roundDetail.forecastRound().round(), roundDetail.leagueName());
            return Optional.empty();
        }
        log.info("[REVIEWS] No match found for the forecast of {} against {} in round {} of {} after {} days: reviewed as not played",
                detail.team(), detail.opponent(), roundDetail.forecastRound().round(), roundDetail.leagueName(),
                maxAge.toDays());
        List<Standing> standings = standings(standingsPerRound, leagueSeason, roundDetail);
        return Optional.of(new ForecastReview(reviewId(roundDetail), roundDetail.leagueName(), roundDetail.countryCode(),
                detail.matchId(), detail.nextMatchDate(), detail.team(), detail.opponent(), isHome(detail),
                rankOf(detail.team(), standings), rankOf(detail.opponent(), standings), detail.totalPoints(),
                null, null, MatchOutcome.NOT_PLAYED, null, clock.instant()));
    }

    private List<Standing> standings(Map<Integer, List<Standing>> standingsPerRound, LeagueSeason leagueSeason,
                                     RoundForecastDetail detail) {
        return standingsPerRound.computeIfAbsent(detail.forecastRound().round(),
                round -> resultForecastApi.findStoredStandings(leagueSeason.leagueId(), leagueSeason.season(), round)
                        .orElse(List.of()));
    }

    /**
     * The date of the match: its current date (a postponed match may have been given a new date), or else the date
     * the forecast was made for.
     */
    private static LocalDate matchDateOf(Result match, RoundForecastDetail detail) {
        return match.matchDate() != null ? match.matchDate() : detail.forecastDetail().nextMatchDate();
    }

    private static boolean isBefore(LocalDate date, LocalDate oldestMatchDate) {
        return date != null && date.isBefore(oldestMatchDate);
    }

    private static boolean isHomeIn(Result match, RoundForecastDetail detail) {
        return match.homeTeam().equals(detail.forecastDetail().team());
    }

    /**
     * The match of the forecast: by its id when the forecast kept it, otherwise by round and teams.
     */
    static Optional<Result> findMatch(List<Result> results, RoundForecastDetail roundDetail) {
        ForecastDetail detail = roundDetail.forecastDetail();
        if (detail.matchId() != null) {
            return results.stream().filter(result -> result.resultId() == detail.matchId()).findFirst();
        }
        boolean home = isHome(detail);
        String homeTeam = home ? detail.team() : detail.opponent();
        String awayTeam = home ? detail.opponent() : detail.team();
        return results.stream()
                .filter(result -> result.round() == roundDetail.forecastRound().round())
                .filter(result -> result.homeTeam().equals(homeTeam) && result.awayTeam().equals(awayTeam))
                .findFirst();
    }

    private static boolean isReviewable(Result match) {
        String status = match.matchStatus();
        return status != null && (PLAYED_STATUSES.contains(status) || NOT_PLAYED_STATUSES.contains(status));
    }

    private ForecastReview review(RoundForecastDetail roundDetail, Result match, MatchOutcome outcome,
                                  List<Standing> standings) {
        ForecastDetail detail = roundDetail.forecastDetail();
        boolean home = isHomeIn(match, roundDetail);
        boolean played = outcome != MatchOutcome.NOT_PLAYED;
        return new ForecastReview(
                reviewId(roundDetail),
                roundDetail.leagueName(),
                roundDetail.countryCode(),
                match.resultId(),
                match.matchDate(),
                detail.team(),
                detail.opponent(),
                home,
                rankOf(detail.team(), standings),
                rankOf(detail.opponent(), standings),
                detail.totalPoints(),
                played ? (home ? match.homeTeamScore() : match.awayTeamScore()) : null,
                played ? (home ? match.awayTeamScore() : match.homeTeamScore()) : null,
                outcome,
                played ? outcome == MatchOutcome.WIN : null,
                clock.instant());
    }

    static MatchOutcome outcome(Result match, boolean home) {
        if (match.matchStatus() != null && NOT_PLAYED_STATUSES.contains(match.matchStatus())) {
            return MatchOutcome.NOT_PLAYED;
        }
        if (match.homeTeamHasWon()) {
            return home ? MatchOutcome.WIN : MatchOutcome.LOSS;
        }
        if (match.homeTeamHasLost()) {
            return home ? MatchOutcome.LOSS : MatchOutcome.WIN;
        }
        return MatchOutcome.DRAW;
    }

    private static Integer rankOf(String team, List<Standing> standings) {
        return standings.stream()
                .filter(standing -> standing.teamName().equals(team))
                .map(Standing::rank)
                .findFirst()
                .orElse(null);
    }

    private static boolean isHome(ForecastDetail detail) {
        return detail.team().equals(detail.nextMatchHomeTeam());
    }

    private static ForecastReviewId reviewId(RoundForecastDetail detail) {
        ForecastRound round = detail.forecastRound();
        return new ForecastReviewId(round.leagueId(), round.season(), round.round(), detail.forecastDetail().team());
    }

    private record LeagueSeason(int leagueId, int season) {
        static LeagueSeason of(ForecastRound round) {
            return new LeagueSeason(round.leagueId(), round.season());
        }
    }
}
