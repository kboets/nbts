import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { ReviewRoundsComponent, skippedLabel } from './review-rounds.component';
import { ReviewService } from '../../service/review.service';
import { ForecastReview, LeagueRoundReviews, RoundReviews } from '../../shared/models/forecastReview';

function review(overrides: Partial<ForecastReview>): ForecastReview {
    return {
        leagueId: 144, season: 2026, round: 14, leagueName: 'Jupiler Pro League', countryCode: 'BE',
        matchId: 1, matchDate: '2026-12-13', team: 'Gent', opponent: 'Kortrijk', home: true,
        teamRank: 2, opponentRank: 15, forecastPoints: 180, teamGoals: 3, opponentGoals: 1,
        outcome: 'WIN', success: true, reviewedAt: '2026-12-14T06:00:00Z', ...overrides
    };
}

function league(overrides: Partial<LeagueRoundReviews>): LeagueRoundReviews {
    return {
        leagueId: 144, leagueName: 'Jupiler Pro League', countryCode: 'BE', season: 2026, round: 14,
        counts: { reviewed: 1, played: 1, wins: 1, draws: 0, losses: 0, notPlayed: 0, successRate: 100 },
        reviews: [review({})], skippedRounds: [], ...overrides
    };
}

const JUPILER = league({
    counts: { reviewed: 3, played: 2, wins: 1, draws: 0, losses: 1, notPlayed: 1, successRate: 50 },
    reviews: [
        review({}),
        review({ team: 'Brugge', opponent: 'Antwerp', home: false, teamRank: 1, opponentRank: 8, teamGoals: 0,
            opponentGoals: 2, outcome: 'LOSS', success: false, forecastPoints: 170 }),
        review({ team: 'Genk', opponent: 'Mechelen', teamGoals: null, opponentGoals: null, outcome: 'NOT_PLAYED',
            success: null, forecastPoints: 165 })
    ]
});
const BUNDESLIGA = league({
    leagueId: 78, leagueName: 'Bundesliga', countryCode: 'DE', round: 13,
    counts: { reviewed: 1, played: 1, wins: 1, draws: 0, losses: 0, notPlayed: 0, successRate: 100 },
    reviews: [review({ leagueId: 78, team: 'Bayern', opponent: 'Mainz', round: 13 })]
});

describe('ReviewRoundsComponent', () => {
    let reviewService: jasmine.SpyObj<ReviewService>;

    async function create(responses: Record<number, RoundReviews>) {
        reviewService = jasmine.createSpyObj<ReviewService>('ReviewService', ['getRoundReviews']);
        reviewService.getRoundReviews.and.callFake((back: number) => of(responses[back]));
        await TestBed.configureTestingModule({
            imports: [ReviewRoundsComponent],
            providers: [provideZonelessChangeDetection(), { provide: ReviewService, useValue: reviewService }]
        }).compileComponents();
        const fixture = TestBed.createComponent(ReviewRoundsComponent);
        fixture.componentRef.setInput('algorithm', 'initial');
        await fixture.whenStable();
        return fixture;
    }

    function text(element: HTMLElement): string {
        return element.textContent!.replace(/\s+/g, ' ').trim();
    }

    function cells(row: Element): string[] {
        return Array.from(row.querySelectorAll('td')).map((cell) => text(cell));
    }

    function button(element: HTMLElement, label: string): HTMLButtonElement {
        return Array.from(element.querySelectorAll('button')).find((b) => text(b).includes(label))!;
    }

    it('shows a table per league with the most recent round', async () => {
        const fixture = await create({ 0: { back: 0, hasOlder: true, leagues: [BUNDESLIGA, JUPILER] } });
        const element: HTMLElement = fixture.nativeElement;

        expect(reviewService.getRoundReviews).toHaveBeenCalledWith(0, 'initial');
        const leagues = element.querySelectorAll('[data-testid="league"]');
        expect(leagues.length).toBe(2);
        expect(text(leagues[0] as HTMLElement)).toContain('Bundesliga (DE) · ronde 13 · seizoen 2026');
        expect(text(leagues[1] as HTMLElement)).toContain('1/2 gewonnen · 50.0%');
        expect(leagues[1].querySelectorAll('tbody tr').length).toBe(3);
        expect(text(element.querySelector('[data-testid="step"]')!)).toBe('Meest recente ronde');
        expect(text(element.querySelector('[data-testid="totals"]')!)).toBe('3 gespeeld · 2 gewonnen · 66.7% · 1 niet gespeeld');
    });

    it('says which played rounds after the shown one have no forecasts to review', async () => {
        const bundesliga = { ...BUNDESLIGA, skippedRounds: [{ season: 2026, round: 14 }] };
        const fixture = await create({ 0: { back: 0, hasOlder: false, leagues: [bundesliga, JUPILER] } });
        const leagues = (fixture.nativeElement as HTMLElement).querySelectorAll('[data-testid="league"]');

        expect(text(leagues[0].querySelector('[data-testid="skipped"]')!)).toBe('Ronde 14: geen voorspellingen vanaf 160 punten');
        expect(leagues[1].querySelector('[data-testid="skipped"]')).toBeNull();
    });

    it('lists several skipped rounds, with the season when it is another one', () => {
        const skipped = (...rounds: [number, number][]) => skippedLabel(league({ skippedRounds: rounds.map(([season, round]) => ({ season, round })) }));

        expect(skipped([2026, 15], [2026, 16])).toBe('Rondes 15 en 16: geen voorspellingen vanaf 160 punten');
        expect(skipped([2026, 15], [2026, 16], [2027, 7])).toBe('Rondes 15, 16 en 7 (2027): geen voorspellingen vanaf 160 punten');
    });

    it('shows the match from the home side, with the ranks, the score and the outcome', async () => {
        const fixture = await create({ 0: { back: 0, hasOlder: false, leagues: [JUPILER] } });
        const rows = (fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr');

        expect(cells(rows[0])).toEqual(['13/12/2026', 'Gent (2) - Kortrijk (15)', '180', '3 - 1', 'Gewonnen']);
        // Brugge played away: Antwerp is the home team, and the score is shown from the home side
        expect(cells(rows[1])).toEqual(['13/12/2026', 'Antwerp (8) - Brugge (1)', '170', '2 - 0', 'Verloren']);
        expect(cells(rows[2])).toEqual(['13/12/2026', 'Genk (2) - Mechelen (15)', '165', '', 'Niet gespeeld']);
    });

    it('steps one round back and forward again', async () => {
        const fixture = await create({
            0: { back: 0, hasOlder: true, leagues: [JUPILER] },
            1: { back: 1, hasOlder: false, leagues: [league({ round: 13 })] }
        });
        const element: HTMLElement = fixture.nativeElement;
        expect(button(element, 'Nieuwer').disabled).toBeTrue();

        button(element, 'Ouder').click();
        await fixture.whenStable();

        expect(reviewService.getRoundReviews).toHaveBeenCalledWith(1, 'initial');
        expect(text(element.querySelector('[data-testid="step"]')!)).toBe('1 ronde terug');
        expect(text(element.querySelector('[data-testid="league"]')!)).toContain('ronde 13');
        expect(button(element, 'Ouder').disabled).toBeTrue();
        expect(button(element, 'Nieuwer').disabled).toBeFalse();

        button(element, 'Nieuwer').click();
        await fixture.whenStable();

        expect(reviewService.getRoundReviews.calls.mostRecent().args).toEqual([0, 'initial']);
        expect(text(element.querySelector('[data-testid="league"]')!)).toContain('ronde 14');
    });

    it('starts at the most recent round again for another algorithm', async () => {
        const fixture = await create({
            0: { back: 0, hasOlder: true, leagues: [JUPILER] },
            1: { back: 1, hasOlder: false, leagues: [league({ round: 13 })] }
        });
        fixture.componentInstance.older();
        await fixture.whenStable();

        fixture.componentRef.setInput('algorithm', 'form');
        await fixture.whenStable();

        expect(reviewService.getRoundReviews.calls.allArgs()).toEqual([[0, 'initial'], [1, 'initial'], [0, 'form']]);
        expect(text(fixture.nativeElement.querySelector('[data-testid="step"]')!)).toBe('Meest recente ronde');
    });

    it('says when there are no reviews yet', async () => {
        const fixture = await create({ 0: { back: 0, hasOlder: false, leagues: [] } });

        expect(text(fixture.nativeElement)).toContain('Nog geen reviews');
        expect(button(fixture.nativeElement, 'Ouder').disabled).toBeTrue();
    });

    it('shows an error when the reviews cannot be loaded', async () => {
        await TestBed.configureTestingModule({
            imports: [ReviewRoundsComponent],
            providers: [
                provideZonelessChangeDetection(),
                { provide: ReviewService, useValue: { getRoundReviews: () => throwError(() => new HttpErrorResponse({ status: 500, statusText: 'Server Error' })) } }
            ]
        }).compileComponents();
        const fixture = TestBed.createComponent(ReviewRoundsComponent);
        fixture.componentRef.setInput('algorithm', 'initial');
        await fixture.whenStable();

        expect(text(fixture.nativeElement)).toContain('Server returned code: 500');
    });
});
