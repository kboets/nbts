import { Component } from '@angular/core';
import { TabsModule } from 'primeng/tabs';
import { ReviewRoundsComponent } from './review-rounds.component';
import { ReviewLeaguesComponent } from './review-leagues.component';

/**
 * The reviews of the forecasts: how the forecasts with at least 160 points turned out.
 * Per round (one round of every league, stepping back in time) or per league (all its rounds).
 */
@Component({
    selector: 'app-reviews',
    standalone: true,
    imports: [TabsModule, ReviewRoundsComponent, ReviewLeaguesComponent],
    templateUrl: './reviews.component.html'
})
export class ReviewsComponent {}
