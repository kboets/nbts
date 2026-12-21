import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { ReviewsComponent } from './reviews.component';
import { ReviewService } from '../../service/review.service';

describe('ReviewsComponent', () => {
    it('shows the reviews per round first, with a tab per league and per points', async () => {
        const reviewService = jasmine.createSpyObj<ReviewService>('ReviewService', ['getRoundReviews', 'getSummary', 'getReviews']);
        reviewService.getRoundReviews.and.returnValue(of({ back: 0, hasOlder: false, leagues: [] }));
        reviewService.getSummary.and.returnValue(of({ total: { reviewed: 0, played: 0, wins: 0, draws: 0, losses: 0, notPlayed: 0, successRate: null }, perLeague: [], perPointsRange: [] }));
        await TestBed.configureTestingModule({
            imports: [ReviewsComponent],
            providers: [provideZonelessChangeDetection(), { provide: ReviewService, useValue: reviewService }]
        }).compileComponents();

        const fixture = TestBed.createComponent(ReviewsComponent);
        await fixture.whenStable();

        const tabs = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('[role="tab"]')).map((tab) => tab.textContent!.trim());
        expect(tabs).toEqual(['Per ronde', 'Per competitie', 'Per punten']);
        expect(reviewService.getRoundReviews).toHaveBeenCalledWith(0);
        expect(fixture.nativeElement.textContent).toContain('Meest recente ronde');
    });
});
