import {provideZonelessChangeDetection} from '@angular/core';
import {TestBed} from '@angular/core/testing';
import {ReviewsComponent} from './reviews.component';

describe('ReviewsComponent', () => {
    it('shows the review page', async () => {
        await TestBed.configureTestingModule({
            imports: [ReviewsComponent],
            providers: [provideZonelessChangeDetection()]
        }).compileComponents();

        const fixture = TestBed.createComponent(ReviewsComponent);
        await fixture.whenStable();

        expect(fixture.nativeElement.textContent).toContain('Review');
    });
});
