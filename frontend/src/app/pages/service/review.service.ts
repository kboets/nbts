import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { ForecastReview, MatchOutcome, ReviewSummary, RoundReviews } from '../shared/models/forecastReview';
import { Page } from '../shared/models/page';

/** Which reviews to read; a field left out does not filter, except the algorithm. */
export interface ReviewFilter {
    /** only the reviews of the forecasts of this algorithm; the default algorithm when left out */
    algorithm?: string;
    /** only the reviews of this league (all seasons) */
    leagueId?: number;
    outcome?: MatchOutcome;
    /** only the reviews of forecasts with at least this many points */
    minPoints?: number;
}

@Injectable({
    providedIn: 'root'
})
export class ReviewService {
    private baseUrl = '/nbts/api/forecasts/reviews';
    private http = inject(HttpClient);

    /**
     * One reviewed round of every league.
     * @param back 0 for the most recent reviewed round of every league, 1 for the one before that, and so on
     * @param algorithm the algorithm of the reviewed forecasts
     */
    getRoundReviews(back: number, algorithm: string): Observable<RoundReviews> {
        return this.http.get<RoundReviews>(`${this.baseUrl}/rounds`, { params: { back, algorithm } });
    }

    /**
     * A page of reviews, most recent matches first.
     * @param filter which reviews; see {@link ReviewFilter}
     */
    getReviews(page: number, size: number, filter: ReviewFilter = {}): Observable<Page<ForecastReview>> {
        const params: Record<string, string | number> = { page, size };
        if (filter.algorithm !== undefined) {
            params['algorithm'] = filter.algorithm;
        }
        if (filter.leagueId !== undefined) {
            params['leagueId'] = filter.leagueId;
        }
        if (filter.outcome !== undefined) {
            params['outcome'] = filter.outcome;
        }
        if (filter.minPoints !== undefined) {
            params['minPoints'] = filter.minPoints;
        }
        return this.http.get<Page<ForecastReview>>(this.baseUrl, { params });
    }

    /**
     * How the reviewed forecasts turned out: in total, per league and per range of forecast points.
     * @param algorithm the algorithm of the reviewed forecasts
     * @param minPoints only the reviews of forecasts with at least this many points; leave out for all reviews
     */
    getSummary(algorithm: string, minPoints?: number): Observable<ReviewSummary> {
        const params: Record<string, string | number> = minPoints === undefined ? { algorithm } : { algorithm, minPoints };
        return this.http.get<ReviewSummary>(`${this.baseUrl}/summary`, { params });
    }
}
