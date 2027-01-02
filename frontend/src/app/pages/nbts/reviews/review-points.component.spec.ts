import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Observable, of, throwError } from 'rxjs';
import { ReviewPointsComponent, rangeLabel } from './review-points.component';
import { ReviewService } from '../../service/review.service';
import { ReviewSummary } from '../../shared/models/forecastReview';

const SUMMARY: ReviewSummary = {
    total: { reviewed: 6, played: 5, wins: 3, draws: 1, losses: 1, notPlayed: 1, successRate: 60 },
    perLeague: [],
    perPointsRange: [
        { minPoints: 160, maxPoints: 179, counts: { reviewed: 3, played: 2, wins: 1, draws: 1, losses: 0, notPlayed: 1, successRate: 50 } },
        { minPoints: 200, maxPoints: 219, counts: { reviewed: 1, played: 1, wins: 0, draws: 0, losses: 1, notPlayed: 0, successRate: 0 } },
        { minPoints: 240, maxPoints: null, counts: { reviewed: 2, played: 2, wins: 2, draws: 0, losses: 0, notPlayed: 0, successRate: 100 } }
    ]
};

describe('ReviewPointsComponent', () => {
    async function create(summary: Observable<ReviewSummary>) {
        const reviewService = jasmine.createSpyObj<ReviewService>('ReviewService', ['getSummary']);
        reviewService.getSummary.and.returnValue(summary);
        await TestBed.configureTestingModule({
            imports: [ReviewPointsComponent],
            providers: [provideZonelessChangeDetection(), { provide: ReviewService, useValue: reviewService }]
        }).compileComponents();
        const fixture = TestBed.createComponent(ReviewPointsComponent);
        fixture.componentRef.setInput('algorithm', 'initial');
        await fixture.whenStable();
        return { fixture, reviewService };
    }

    function text(element: Element): string {
        return element.textContent!.replace(/\s+/g, ' ').trim();
    }

    it('shows a row per points range from the lowest up, then the total', async () => {
        const { fixture, reviewService } = await create(of(SUMMARY));

        expect(reviewService.getSummary).toHaveBeenCalledOnceWith('initial');
        const rows = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('[data-testid="points-row"]'));
        expect(rows.map((row) => Array.from(row.querySelectorAll('td')).map((cell) => text(cell)))).toEqual([
            ['160 - 179', '2', '1', '1', '0', '50.0%'],
            ['200 - 219', '1', '0', '0', '1', '0.0%'],
            ['240+', '2', '2', '0', '0', '100.0%'],
            ['Totaal', '5', '3', '1', '1', '60.0%']
        ]);
        expect(rows[3].classList).toContain('font-semibold');
        expect(rows[0].querySelector('p-progressbar')).not.toBeNull();
    });

    it('shows the summary of another algorithm', async () => {
        const { fixture, reviewService } = await create(of(SUMMARY));
        reviewService.getSummary.and.returnValue(of({ ...SUMMARY, perPointsRange: SUMMARY.perPointsRange.slice(0, 1) }));

        fixture.componentRef.setInput('algorithm', 'form');
        await fixture.whenStable();

        expect(reviewService.getSummary.calls.mostRecent().args).toEqual(['form']);
        expect(fixture.nativeElement.querySelectorAll('[data-testid="points-row"]').length).toBe(2);
    });

    it('shows no success rate for a range without played matches', async () => {
        const notPlayed = { reviewed: 1, played: 0, wins: 0, draws: 0, losses: 0, notPlayed: 1, successRate: null };
        const { fixture } = await create(of({ total: notPlayed, perLeague: [], perPointsRange: [{ minPoints: 180, maxPoints: 199, counts: notPlayed }] }));

        const firstRow = (fixture.nativeElement as HTMLElement).querySelector('[data-testid="points-row"]')!;
        expect(text(firstRow.querySelectorAll('td')[5])).toBe('-');
        expect(firstRow.querySelector('p-progressbar')).toBeNull();
    });

    it('says when there are no reviews yet', async () => {
        const nothing = { reviewed: 0, played: 0, wins: 0, draws: 0, losses: 0, notPlayed: 0, successRate: null };
        const { fixture } = await create(of({ total: nothing, perLeague: [], perPointsRange: [] }));

        expect(text(fixture.nativeElement)).toContain('Nog geen reviews');
    });

    it('shows an error when the summary cannot be loaded', async () => {
        const { fixture } = await create(throwError(() => new HttpErrorResponse({ status: 500, statusText: 'Server Error' })));

        expect(text(fixture.nativeElement)).toContain('Server returned code: 500');
    });

    it('labels a range by its bounds, the last one as open-ended', () => {
        expect(rangeLabel({ minPoints: 160, maxPoints: 179, counts: SUMMARY.total })).toBe('160 - 179');
        expect(rangeLabel({ minPoints: 240, maxPoints: null, counts: SUMMARY.total })).toBe('240+');
    });
});
