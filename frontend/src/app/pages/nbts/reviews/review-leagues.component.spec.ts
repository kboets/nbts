import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { ReviewLeaguesComponent } from './review-leagues.component';
import { ReviewFilter, ReviewService } from '../../service/review.service';
import { ForecastReview, ReviewSummary } from '../../shared/models/forecastReview';
import { Page } from '../../shared/models/page';

function review(overrides: Partial<ForecastReview>): ForecastReview {
    return {
        leagueId: 144, season: 2026, round: 14, leagueName: 'Jupiler Pro League', countryCode: 'BE',
        matchId: 1, matchDate: '2026-12-13', team: 'Gent', opponent: 'Kortrijk', home: true,
        teamRank: 2, opponentRank: 15, forecastPoints: 180, teamGoals: 3, opponentGoals: 1,
        outcome: 'WIN', success: true, reviewedAt: '2026-12-14T06:00:00Z', ...overrides
    };
}

function page(reviews: ForecastReview[], number = 0, size = 20, totalElements = reviews.length): Page<ForecastReview> {
    return { content: reviews, page: { number, size, totalElements, totalPages: Math.ceil(totalElements / size) } };
}

const SUMMARY: ReviewSummary = {
    total: { reviewed: 5, played: 4, wins: 3, draws: 1, losses: 0, notPlayed: 1, successRate: 75 },
    perLeague: [
        { leagueId: 78, leagueName: 'Bundesliga', countryCode: 'DE',
            counts: { reviewed: 1, played: 1, wins: 1, draws: 0, losses: 0, notPlayed: 0, successRate: 100 } },
        { leagueId: 144, leagueName: 'Jupiler Pro League', countryCode: 'BE',
            counts: { reviewed: 4, played: 3, wins: 2, draws: 1, losses: 0, notPlayed: 1, successRate: 66.7 } }
    ],
    perPointsRange: []
};

/** at 200+ only the Jupiler Pro League has reviews left */
const SUMMARY_AT_200: ReviewSummary = {
    total: { reviewed: 1, played: 1, wins: 0, draws: 0, losses: 1, notPlayed: 0, successRate: 0 },
    perLeague: [
        { leagueId: 144, leagueName: 'Jupiler Pro League', countryCode: 'BE',
            counts: { reviewed: 1, played: 1, wins: 0, draws: 0, losses: 1, notPlayed: 0, successRate: 0 } }
    ],
    perPointsRange: []
};

describe('ReviewLeaguesComponent', () => {
    let reviewService: jasmine.SpyObj<ReviewService>;

    async function create(summary = of(SUMMARY), thresholdSummary = of(SUMMARY_AT_200)) {
        reviewService = jasmine.createSpyObj<ReviewService>('ReviewService', ['getSummary', 'getReviews']);
        reviewService.getSummary.and.callFake((_algorithm: string, minPoints?: number) => (minPoints === undefined ? summary : thresholdSummary));
        reviewService.getReviews.and.callFake((pageNumber: number, size: number, filter: ReviewFilter = {}) =>
            of(page([review({ leagueId: filter.leagueId, round: 14 - pageNumber }), review({ leagueId: filter.leagueId, season: 2025, round: 30, team: 'Brugge' })], pageNumber, size, 45)));
        await TestBed.configureTestingModule({
            imports: [ReviewLeaguesComponent],
            providers: [provideZonelessChangeDetection(), { provide: ReviewService, useValue: reviewService }]
        }).compileComponents();
        const fixture = TestBed.createComponent(ReviewLeaguesComponent);
        fixture.componentRef.setInput('algorithm', 'initial');
        await fixture.whenStable();
        return fixture;
    }

    function text(element: Element): string {
        return element.textContent!.replace(/\s+/g, ' ').trim();
    }

    function cells(row: Element): string[] {
        return Array.from(row.querySelectorAll('td')).map((cell) => text(cell));
    }

    it('shows the reviews of the first league over all its rounds, with its totals', async () => {
        const fixture = await create();
        const element: HTMLElement = fixture.nativeElement;

        expect(reviewService.getReviews).toHaveBeenCalledOnceWith(0, 20, { algorithm: 'initial', leagueId: 78, minPoints: 160 });
        expect(text(element.querySelector('[data-testid="league-totals"]')!)).toBe('1 gespeeld · 1 gewonnen · 0 gelijk · 0 verloren · 100.0%');
        const rows = element.querySelectorAll('tbody tr');
        expect(rows.length).toBe(2);
        expect(cells(rows[0])).toEqual(['14 (2026)', '13/12/2026', 'Gent (2) - Kortrijk (15)', '180', '3 - 1', 'Gewonnen']);
        expect(cells(rows[1])).toEqual(['30 (2025)', '13/12/2026', 'Brugge (2) - Kortrijk (15)', '180', '3 - 1', 'Gewonnen']);
    });

    it('shows another league from its first page', async () => {
        const fixture = await create();
        fixture.componentInstance.onPage({ first: 20, rows: 20 });
        await fixture.whenStable();
        expect(reviewService.getReviews).toHaveBeenCalledWith(1, 20, { algorithm: 'initial', leagueId: 78, minPoints: 160 });

        fixture.componentInstance.selectLeague(144);
        await fixture.whenStable();

        expect(reviewService.getReviews.calls.mostRecent().args).toEqual([0, 20, { algorithm: 'initial', leagueId: 144, minPoints: 160 }]);
        expect(fixture.componentInstance.page()).toEqual({ first: 0, rows: 20 });
        expect(text(fixture.nativeElement.querySelector('[data-testid="league-totals"]')!))
            .toBe('3 gespeeld · 2 gewonnen · 1 gelijk · 0 verloren · 66.7% · 1 niet gespeeld');
    });

    it('loads another page size from the first page', async () => {
        const fixture = await create();

        fixture.componentInstance.onPage({ first: 0, rows: 50 });
        await fixture.whenStable();

        expect(reviewService.getReviews.calls.mostRecent().args).toEqual([0, 50, { algorithm: 'initial', leagueId: 78, minPoints: 160 }]);
    });

    it('says when there are no reviews yet', async () => {
        const fixture = await create(of({ ...SUMMARY, perLeague: [] }));

        expect(text(fixture.nativeElement)).toContain('Nog geen reviews');
        expect(reviewService.getReviews).not.toHaveBeenCalled();
    });

    it('shows an error when the leagues cannot be loaded', async () => {
        const fixture = await create(throwError(() => new HttpErrorResponse({ status: 500, statusText: 'Server Error' })));

        expect(text(fixture.nativeElement)).toContain('Server returned code: 500');
    });

    it('starts at 160+ without asking a second summary', async () => {
        const fixture = await create();

        expect(fixture.componentInstance.minPoints()).toBe(160);
        expect(reviewService.getSummary).toHaveBeenCalledOnceWith('initial', undefined);
        const buttons = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('[data-testid="min-points"] button, [data-testid="min-points"] [role="radio"], [data-testid="min-points"] .p-togglebutton'));
        expect(buttons.map((button) => text(button))).toEqual(['160+', '170+', '180+', '190+', '200+']);
    });

    it('shows only the reviews and totals of the forecasts with at least the chosen points', async () => {
        const fixture = await create();
        fixture.componentInstance.onPage({ first: 20, rows: 20 });
        await fixture.whenStable();

        fixture.componentInstance.selectMinPoints(200);
        await fixture.whenStable();

        expect(reviewService.getSummary).toHaveBeenCalledWith('initial', 200);
        expect(reviewService.getReviews.calls.mostRecent().args).toEqual([0, 20, { algorithm: 'initial', leagueId: 78, minPoints: 200 }]);
        // the Bundesliga has no reviews of 200+, but stays chosen
        expect(text(fixture.nativeElement.querySelector('[data-testid="league-totals"]')!)).toBe('0 gespeeld · 0 gewonnen · 0 gelijk · 0 verloren');

        fixture.componentInstance.selectLeague(144);
        await fixture.whenStable();

        expect(text(fixture.nativeElement.querySelector('[data-testid="league-totals"]')!)).toBe('1 gespeeld · 0 gewonnen · 0 gelijk · 1 verloren · 0.0%');
        expect(reviewService.getReviews.calls.mostRecent().args).toEqual([0, 20, { algorithm: 'initial', leagueId: 144, minPoints: 200 }]);

        fixture.componentInstance.selectMinPoints(160);
        await fixture.whenStable();

        expect(text(fixture.nativeElement.querySelector('[data-testid="league-totals"]')!)).toBe('3 gespeeld · 2 gewonnen · 1 gelijk · 0 verloren · 66.7% · 1 niet gespeeld');
        expect(reviewService.getSummary).toHaveBeenCalledTimes(2);
    });

    it('shows another algorithm from its first page, and keeps the league, the threshold and the page size', async () => {
        const fixture = await create();
        fixture.componentInstance.selectLeague(144);
        fixture.componentInstance.selectMinPoints(200);
        fixture.componentInstance.onPage({ first: 10, rows: 10 });
        await fixture.whenStable();
        reviewService.getReviews.calls.reset();
        reviewService.getSummary.calls.reset();

        fixture.componentRef.setInput('algorithm', 'form');
        await fixture.whenStable();

        expect(reviewService.getSummary.calls.allArgs()).toEqual([['form', undefined], ['form', 200]]);
        expect(reviewService.getReviews).toHaveBeenCalledOnceWith(0, 10, { algorithm: 'form', leagueId: 144, minPoints: 200 });
    });

    it('keeps the threshold when the chosen button is clicked off', async () => {
        const fixture = await create();
        fixture.componentInstance.selectMinPoints(180);
        await fixture.whenStable();

        fixture.componentInstance.selectMinPoints(null);
        await fixture.whenStable();

        expect(fixture.componentInstance.minPoints()).toBe(180);
    });
});
