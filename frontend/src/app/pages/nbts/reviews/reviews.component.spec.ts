import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { of } from 'rxjs';
import { ReviewsComponent } from './reviews.component';
import { ForecastService } from '../../service/forecast.service';
import { ForecastAlgorithmComponent } from '../../shared/forecast-algorithm.component';
import { ReviewService } from '../../service/review.service';

describe('ReviewsComponent', () => {
    async function create(algorithms: string[]) {
        const reviewService = jasmine.createSpyObj<ReviewService>('ReviewService', ['getRoundReviews', 'getSummary', 'getReviews']);
        reviewService.getRoundReviews.and.returnValue(of({ back: 0, hasOlder: false, leagues: [] }));
        reviewService.getSummary.and.returnValue(of({ total: { reviewed: 0, played: 0, wins: 0, draws: 0, losses: 0, notPlayed: 0, successRate: null }, perLeague: [], perPointsRange: [] }));
        await TestBed.configureTestingModule({
            imports: [ReviewsComponent],
            providers: [provideZonelessChangeDetection(), { provide: ReviewService, useValue: reviewService }, { provide: ForecastService, useValue: { getAlgorithms: () => of(algorithms) } }]
        }).compileComponents();

        const fixture = TestBed.createComponent(ReviewsComponent);
        await fixture.whenStable();
        return { fixture, reviewService };
    }

    it('shows the reviews per round first, with a tab per league and per points', async () => {
        const { fixture, reviewService } = await create(['initial']);

        const tabs = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('[role="tab"]')).map((tab) => tab.textContent!.trim());
        expect(tabs).toEqual(['Per ronde', 'Per competitie', 'Per punten']);
        expect(reviewService.getRoundReviews).toHaveBeenCalledWith(0, 'initial');
        expect(fixture.nativeElement.textContent).toContain('Meest recente ronde');
        expect(fixture.nativeElement.querySelector('[data-testid="algorithm"]')!.textContent).toBe('initial');
    });

    it('chooses between several algorithms, for all tabs', async () => {
        const { fixture, reviewService } = await create(['form', 'initial']);
        expect(fixture.nativeElement.querySelector('app-forecast-algorithm p-select')!.textContent).toContain('initial');

        (fixture.debugElement.query(By.directive(ForecastAlgorithmComponent)).componentInstance as ForecastAlgorithmComponent).algorithm.set('form');
        await fixture.whenStable();

        expect(reviewService.getRoundReviews.calls.mostRecent().args).toEqual([0, 'form']);
        // the tabs per league and per points
        expect(reviewService.getSummary.calls.allArgs().filter(([algorithm]) => algorithm === 'form').length).toBe(2);
    });
});
