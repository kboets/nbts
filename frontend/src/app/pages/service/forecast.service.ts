import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Forecast } from '../shared/models/forecast';
import { ForecastAlgorithm } from '../shared/models/forecastAlgorithm';
import { Page } from '../shared/models/page';

/** The algorithm to start with, as long as it is not deleted. */
export const DEFAULT_ALGORITHM = 'initial';

@Injectable({
    providedIn: 'root'
})
export class ForecastService {
    private baseUrl = '/nbts/api';
    private http = inject(HttpClient);

    /** the names of the algorithms the forecasts are calculated with */
    getAlgorithms(): Observable<string[]> {
        return this.http.get<string[]>(`${this.baseUrl}/forecasts/algorithms`);
    }

    /** the points of one algorithm */
    getAlgorithm(name: string): Observable<ForecastAlgorithm> {
        return this.http.get<ForecastAlgorithm>(`${this.baseUrl}/forecasts/algorithms/${encodeURIComponent(name)}`);
    }

    /** add an algorithm; the API refuses a name that exists (409) */
    addAlgorithm(algorithm: ForecastAlgorithm): Observable<ForecastAlgorithm> {
        return this.http.post<ForecastAlgorithm>(`${this.baseUrl}/forecasts/algorithms`, algorithm);
    }

    /** delete an algorithm with all its forecasts and reviews; the API refuses to delete the only one (409) */
    deleteAlgorithm(name: string): Observable<void> {
        return this.http.delete<void>(`${this.baseUrl}/forecasts/algorithms/${encodeURIComponent(name)}`);
    }

    /** retrieve the forecasts of an algorithm for a specific league, round and season */
    getForecasts(leagueId: number, round: number, season: number, algorithm: string): Observable<Forecast[]> {
        return this.http.get<Forecast[]>(`${this.baseUrl}/forecasts/${leagueId}/${round}/${season}`, { params: { algorithm } });
    }

    /**
     * retrieve all forecasts of the next round of every league, highest total points first (one detail per forecast)
     * @param minPoints only forecasts with at least this many total points; leave out for all forecasts
     */
    getNextRoundForecasts(page: number, size: number, minPoints?: number): Observable<Page<Forecast>> {
        const params: Record<string, number> = { page, size };
        if (minPoints !== undefined) {
            params['minPoints'] = minPoints;
        }
        return this.http.get<Page<Forecast>>(`${this.baseUrl}/forecasts/next`, { params });
    }

    getCurrentRound(leagueId: number, season: number): Observable<number> {
        return this.http.get<number>(`${this.baseUrl}/currentRound/${leagueId}/${season}`);
    }
}
