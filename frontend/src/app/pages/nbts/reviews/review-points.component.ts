import { Component, computed, inject, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { of } from 'rxjs';
import { catchError, map, startWith, switchMap } from 'rxjs/operators';
import { ProgressBarModule } from 'primeng/progressbar';
import { TableModule } from 'primeng/table';
import { ReviewService } from '../../service/review.service';
import { HttpErrorService } from '../../service/http-error.service';
import { OutcomeCounts, PointsRangeSummary, ReviewSummary } from '../../shared/models/forecastReview';

interface SummaryState {
    loading: boolean;
    data?: ReviewSummary;
    error?: string;
}

/** A row of the table: a range of forecast points, or the total of all ranges. */
interface PointsRow {
    label: string;
    counts: OutcomeCounts;
    total: boolean;
}

/**
 * How the reviewed forecasts turned out per range of forecast points (all leagues together): do forecasts with more
 * points win more often?
 */
@Component({
    selector: 'app-review-points',
    standalone: true,
    imports: [CommonModule, ProgressBarModule, TableModule],
    templateUrl: './review-points.component.html'
})
export class ReviewPointsComponent {
    private reviewService = inject(ReviewService);
    private errorService = inject(HttpErrorService);

    /** the algorithm whose forecasts are reviewed */
    readonly algorithm = input.required<string>();

    private readonly state = toSignal(
        toObservable(this.algorithm).pipe(
            switchMap((algorithm) =>
                this.reviewService.getSummary(algorithm).pipe(
                    map((data): SummaryState => ({ loading: false, data })),
                    catchError((error: HttpErrorResponse) => of<SummaryState>({ loading: false, error: this.errorService.formatError(error) })),
                    startWith<SummaryState>({ loading: true })
                )
            )
        ),
        { initialValue: { loading: true } as SummaryState }
    );

    readonly loading = computed(() => this.state().loading);
    readonly error = computed(() => this.state().error);

    /** a row per range of points, from the lowest range up, then the total; empty when there are no reviews */
    readonly rows = computed<PointsRow[]>(() => {
        const summary = this.state().data;
        if (summary === undefined || summary.perPointsRange.length === 0) {
            return [];
        }
        return [
            ...summary.perPointsRange.map((range) => ({ label: rangeLabel(range), counts: range.counts, total: false })),
            { label: 'Totaal', counts: summary.total, total: true }
        ];
    });
}

/** e.g. 160 - 179, or 240+ for the open-ended last range */
export function rangeLabel(range: PointsRangeSummary): string {
    return range.maxPoints === null ? `${range.minPoints}+` : `${range.minPoints} - ${range.maxPoints}`;
}
