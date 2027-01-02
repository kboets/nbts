import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Observable, of } from 'rxjs';
import { catchError, distinctUntilChanged, map, startWith, switchMap } from 'rxjs/operators';
import { SelectModule } from 'primeng/select';
import { SelectButtonModule } from 'primeng/selectbutton';
import { TableLazyLoadEvent, TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { ReviewService } from '../../service/review.service';
import { HttpErrorService } from '../../service/http-error.service';
import { ForecastReview, LeagueSummary, OutcomeCounts, ReviewSummary } from '../../shared/models/forecastReview';
import { Page } from '../../shared/models/page';
import { outcomeLabel, outcomeSeverity, score } from './review-display';
import { ReviewMatchComponent } from './review-match.component';

interface LoadState<T> {
    loading: boolean;
    data?: T;
    error?: string;
}

interface ReviewsRequest {
    algorithm: string;
    leagueId: number;
    minPoints: number;
    first: number;
    rows: number;
}

export const PAGE_SIZES = [10, 20, 50];

/** the lowest threshold: every reviewed forecast has at least this many points */
export const DEFAULT_MIN_POINTS = 160;
/** the thresholds to choose from: only the forecasts with at least that many points */
export const MIN_POINTS_OPTIONS = [160, 170, 180, 190, 200].map((points) => ({ label: `${points}+`, value: points }));

const NO_COUNTS: OutcomeCounts = { reviewed: 0, played: 0, wins: 0, draws: 0, losses: 0, notPlayed: 0, successRate: null };

/**
 * The reviews of one league over all its rounds and seasons, most recent first, with how they turned out in total.
 */
@Component({
    selector: 'app-review-leagues',
    standalone: true,
    imports: [CommonModule, FormsModule, SelectModule, SelectButtonModule, TableModule, TagModule, ReviewMatchComponent],
    templateUrl: './review-leagues.component.html'
})
export class ReviewLeaguesComponent {
    private reviewService = inject(ReviewService);
    private errorService = inject(HttpErrorService);

    protected readonly outcomeLabel = outcomeLabel;
    protected readonly outcomeSeverity = outcomeSeverity;
    protected readonly score = score;
    protected readonly pageSizes = PAGE_SIZES;
    protected readonly minPointsOptions = MIN_POINTS_OPTIONS;

    /** the algorithm whose forecasts are reviewed */
    readonly algorithm = input.required<string>();
    /** only the reviews of forecasts with at least this many points */
    readonly minPoints = signal(DEFAULT_MIN_POINTS);

    private readonly summaryState = toSignal(
        toObservable(this.algorithm).pipe(switchMap((algorithm) => this.loadSummary(algorithm))),
        { initialValue: { loading: true } as LoadState<ReviewSummary> }
    );

    private readonly thresholdRequest = computed(() => ({ algorithm: this.algorithm(), minPoints: this.minPoints() }));
    /** the summary of the chosen threshold; not needed (null) for the lowest threshold, which is the full summary */
    private readonly thresholdSummaryState = toSignal(
        toObservable(this.thresholdRequest).pipe(
            switchMap(({ algorithm, minPoints }) => {
                if (minPoints === DEFAULT_MIN_POINTS) {
                    return of<LoadState<ReviewSummary>>({ loading: false });
                }
                return this.loadSummary(algorithm, minPoints);
            })
        ),
        { initialValue: { loading: false } as LoadState<ReviewSummary> }
    );

    readonly summaryLoading = computed(() => this.summaryState().loading);
    readonly summaryError = computed(() => this.summaryState().error);
    /** the leagues that have reviews, ordered by name */
    readonly leagues = computed(() => this.summaryState().data?.perLeague ?? []);
    readonly leagueOptions = computed(() => this.leagues().map((league) => ({ label: `${league.leagueName} (${league.countryCode})`, value: league.leagueId })));

    private readonly selectedLeagueId = signal<number | undefined>(undefined);
    /** the chosen league, or the first league until one is chosen */
    readonly selectedLeague = computed<LeagueSummary | undefined>(() => this.leagues().find((league) => league.leagueId === this.selectedLeagueId()) ?? this.leagues()[0]);

    /**
     * How the reviews of the chosen league turned out, at the chosen threshold; undefined while loading.
     * The leagues to choose from stay those of the full summary, so a league with no reviews at a higher threshold
     * can still be chosen: it then has no reviews.
     */
    readonly selectedCounts = computed<OutcomeCounts | undefined>(() => {
        const league = this.selectedLeague();
        if (league === undefined) {
            return undefined;
        }
        if (this.minPoints() === DEFAULT_MIN_POINTS) {
            return league.counts;
        }
        const threshold = this.thresholdSummaryState();
        if (threshold.loading || threshold.data === undefined) {
            return undefined;
        }
        return threshold.data.perLeague.find((other) => other.leagueId === league.leagueId)?.counts ?? NO_COUNTS;
    });
    readonly thresholdSummaryError = computed(() => this.thresholdSummaryState().error);

    /** the first row and the number of rows of the shown page; another algorithm starts at its first page */
    readonly page = linkedSignal<string, { first: number; rows: number }>({
        source: this.algorithm,
        computation: (_algorithm, previous) => ({ first: 0, rows: previous?.value.rows ?? 20 })
    });

    private readonly request = computed<ReviewsRequest | undefined>(() => {
        const league = this.selectedLeague();
        return league === undefined ? undefined : { algorithm: this.algorithm(), leagueId: league.leagueId, minPoints: this.minPoints(), ...this.page() };
    });

    private readonly reviewsState = toSignal(
        toObservable(this.request).pipe(
            distinctUntilChanged((previous, current) => JSON.stringify(previous) === JSON.stringify(current)),
            switchMap((request) => {
                if (request === undefined) {
                    return of<LoadState<Page<ForecastReview>>>({ loading: false });
                }
                return this.reviewService.getReviews(Math.floor(request.first / request.rows), request.rows, { algorithm: request.algorithm, leagueId: request.leagueId, minPoints: request.minPoints }).pipe(
                    map((data): LoadState<Page<ForecastReview>> => ({ loading: false, data })),
                    catchError((error: HttpErrorResponse) => of<LoadState<Page<ForecastReview>>>({ loading: false, error: this.errorService.formatError(error) })),
                    startWith<LoadState<Page<ForecastReview>>>({ loading: true })
                );
            })
        ),
        { initialValue: { loading: true } as LoadState<Page<ForecastReview>> }
    );

    readonly reviewsLoading = computed(() => this.reviewsState().loading);
    readonly reviewsError = computed(() => this.reviewsState().error);
    readonly reviews = computed(() => this.reviewsState().data?.content ?? []);
    readonly totalReviews = computed(() => this.reviewsState().data?.page.totalElements ?? 0);

    selectLeague(leagueId: number) {
        this.selectedLeagueId.set(leagueId);
        this.page.update((page) => ({ first: 0, rows: page.rows }));
    }

    selectMinPoints(minPoints: number | null) {
        // a select button can be clicked off: keep the current threshold then
        if (minPoints === null || minPoints === this.minPoints()) {
            return;
        }
        this.minPoints.set(minPoints);
        this.page.update((page) => ({ first: 0, rows: page.rows }));
    }

    onPage(event: TableLazyLoadEvent) {
        const rows = event.rows ?? this.page().rows;
        const first = event.first ?? 0;
        if (first !== this.page().first || rows !== this.page().rows) {
            this.page.set({ first, rows });
        }
    }

    private loadSummary(algorithm: string, minPoints?: number): Observable<LoadState<ReviewSummary>> {
        return this.reviewService.getSummary(algorithm, minPoints).pipe(
            map((data): LoadState<ReviewSummary> => ({ loading: false, data })),
            catchError((error: HttpErrorResponse) => of<LoadState<ReviewSummary>>({ loading: false, error: this.errorService.formatError(error) })),
            startWith<LoadState<ReviewSummary>>({ loading: true })
        );
    }
}
