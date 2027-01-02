import { Routes } from '@angular/router';
import { LeaguesComponent } from './leagues/leagues.component';
import { ResultsComponent } from './results/results.component';
import { ForecastsComponent } from './forecasts/forecasts.component';
import { ReviewsComponent } from './reviews/reviews.component';
import { ConfigurationComponent } from './configuration/configuration.component';

export default [
    { path: 'leagues', component: LeaguesComponent },
    { path: 'results', component: ResultsComponent },
    { path: 'forecasts', component: ForecastsComponent },
    { path: 'reviews', component: ReviewsComponent },
    { path: 'configuration', component: ConfigurationComponent }
] as Routes;
