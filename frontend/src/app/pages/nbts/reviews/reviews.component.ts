import { Component, signal } from '@angular/core';
import { TabsModule } from 'primeng/tabs';
import { DEFAULT_ALGORITHM } from '../../service/forecast.service';
import { ForecastAlgorithmComponent } from '../../shared/forecast-algorithm.component';
import { ReviewRoundsComponent } from './review-rounds.component';
import { ReviewLeaguesComponent } from './review-leagues.component';
import { ReviewPointsComponent } from './review-points.component';

/**
 * The reviews of the forecasts: how the forecasts with at least 160 points turned out.
 * Per round (one round of every league, stepping back in time), per league (all its rounds) or per range of forecast
 * points (all leagues together), always of the forecasts of one algorithm.
 */
@Component({
    selector: 'app-reviews',
    standalone: true,
    imports: [TabsModule, ForecastAlgorithmComponent, ReviewRoundsComponent, ReviewLeaguesComponent, ReviewPointsComponent],
    templateUrl: './reviews.component.html'
})
export class ReviewsComponent {
    /** the algorithm whose forecasts are reviewed, for all tabs */
    readonly algorithm = signal(DEFAULT_ALGORITHM);
}
