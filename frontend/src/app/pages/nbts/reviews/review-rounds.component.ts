import { Component, computed, inject, input, linkedSignal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { of } from 'rxjs';
import { catchError, map, startWith, switchMap } from 'rxjs/operators';
import { ButtonModule } from 'primeng/button';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { ReviewService } from '../../service/review.service';
import { HttpErrorService } from '../../service/http-error.service';
import { LeagueRoundReviews, OutcomeCounts, RoundReviews } from '../../shared/models/forecastReview';
import { outcomeLabel, outcomeSeverity, score } from './review-display';
import { ReviewMatchComponent } from './review-match.component';
import { DEFAULT_MIN_POINTS } from './review-leagues.component';

interface RoundReviewsState {
    loading: boolean;
    data?: RoundReviews;
    error?: string;
}

/**
 * One reviewed round of every league, in a table per league: the most recent reviewed round, or one further back.
 */
@Component({
    selector: 'app-review-rounds',
    standalone: true,
    imports: [CommonModule, ButtonModule, TableModule, TagModule, ReviewMatchComponent],
    templateUrl: './review-rounds.component.html'
})
export class ReviewRoundsComponent {
    private reviewService = inject(ReviewService);
    private errorService = inject(HttpErrorService);

    protected readonly outcomeLabel = outcomeLabel;
    protected readonly outcomeSeverity = outcomeSeverity;
    protected readonly score = score;
    protected readonly skippedLabel = skippedLabel;

    /** the algorithm whose forecasts are reviewed */
    readonly algorithm = input.required<string>();
    /**
     * how many reviewed rounds back in time: 0 is the most recent reviewed round of every league. Another algorithm
     * starts at 0 again: it may have fewer reviewed rounds.
     */
    readonly back = linkedSignal({ source: this.algorithm, computation: () => 0 });
    private readonly request = computed(() => ({ back: this.back(), algorithm: this.algorithm() }));

    private readonly state = toSignal(
        toObservable(this.request).pipe(
            switchMap(({ back, algorithm }) =>
                this.reviewService.getRoundReviews(back, algorithm).pipe(
                    map((data): RoundReviewsState => ({ loading: false, data })),
                    catchError((error: HttpErrorResponse) => of<RoundReviewsState>({ loading: false, error: this.errorService.formatError(error) })),
                    startWith<RoundReviewsState>({ loading: true })
                )
            )
        ),
        { initialValue: { loading: true } as RoundReviewsState }
    );

    readonly loading = computed(() => this.state().loading);
    readonly error = computed(() => this.state().error);
    readonly leagues = computed(() => this.state().data?.leagues ?? []);
    readonly hasOlder = computed(() => this.state().data?.hasOlder ?? false);

    /** the counts of all leagues together */
    readonly totals = computed<OutcomeCounts>(() => {
        const totals = this.leagues().reduce(
            (sum, league) => ({
                reviewed: sum.reviewed + league.counts.reviewed,
                played: sum.played + league.counts.played,
                wins: sum.wins + league.counts.wins,
                draws: sum.draws + league.counts.draws,
                losses: sum.losses + league.counts.losses,
                notPlayed: sum.notPlayed + league.counts.notPlayed,
                successRate: null
            }),
            { reviewed: 0, played: 0, wins: 0, draws: 0, losses: 0, notPlayed: 0, successRate: null } as OutcomeCounts
        );
        return { ...totals, successRate: totals.played === 0 ? null : Math.round((totals.wins * 1000) / totals.played) / 10 };
    });

    readonly stepLabel = computed(() => {
        const back = this.back();
        if (back === 0) {
            return 'Meest recente ronde';
        }
        return back === 1 ? '1 ronde terug' : `${back} rondes terug`;
    });

    older() {
        if (this.hasOlder() && !this.loading()) {
            this.back.update((back) => back + 1);
        }
    }

    newer() {
        if (this.back() > 0 && !this.loading()) {
            this.back.update((back) => back - 1);
        }
    }
}

/** Why there are no reviews of the rounds after the shown one, e.g. "Rondes 14 en 15: geen voorspellingen vanaf 160 punten". */
export function skippedLabel(league: LeagueRoundReviews): string {
    const rounds = league.skippedRounds.map((skipped) => (skipped.season === league.season ? `${skipped.round}` : `${skipped.round} (${skipped.season})`));
    const list = rounds.length === 1 ? `Ronde ${rounds[0]}` : `Rondes ${rounds.slice(0, -1).join(', ')} en ${rounds.at(-1)}`;
    return `${list}: geen voorspellingen vanaf ${DEFAULT_MIN_POINTS} punten`;
}
