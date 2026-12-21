import { Component, computed, inject, signal } from '@angular/core';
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
import { OutcomeCounts, RoundReviews } from '../../shared/models/forecastReview';
import { outcomeLabel, outcomeSeverity, score } from './review-display';
import { ReviewMatchComponent } from './review-match.component';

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

    /** how many reviewed rounds back in time: 0 is the most recent reviewed round of every league */
    readonly back = signal(0);

    private readonly state = toSignal(
        toObservable(this.back).pipe(
            switchMap((back) =>
                this.reviewService.getRoundReviews(back).pipe(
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
