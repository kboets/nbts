import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Forecast } from '../shared/models/forecast';
import { Page } from '../shared/models/page';

@Injectable({
    providedIn: 'root'
})
export class ForecastService {
    private baseUrl = '/nbts/api';
    private http = inject(HttpClient);

    /**  retrieve the forecasts for a specific league,round and season */
    getForecasts(leagueId: number, round: number, season: number): Observable<Forecast[]> {
        return this.http.get<Forecast[]>(`${this.baseUrl}/forecasts/${leagueId}/${round}/${season}`);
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
