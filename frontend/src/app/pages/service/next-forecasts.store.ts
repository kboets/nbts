import { Injectable, signal, WritableSignal } from '@angular/core';

/** Default minimum points of the next round forecasts on the dashboard. */
export const NEXT_FORECASTS_DEFAULT_MIN_POINTS = 160;

/**
 * Shared state of the next round forecasts on the dashboard: the chosen minimum points (set in the forecasts widget)
 * and how many forecasts reach it (shown in the stats widget).
 */
@Injectable({
    providedIn: 'root'
})
export class NextForecastsStore {
    /** Only forecasts with at least this many total points count */
    minPoints: WritableSignal<number> = signal(NEXT_FORECASTS_DEFAULT_MIN_POINTS);

    /** Number of forecasts that reach the minimum points, or null while not loaded */
    total: WritableSignal<number | null> = signal(null);

    /** Loading flag for async fetches */
    loading: WritableSignal<boolean> = signal(false);

    /** Error message when a fetch fails */
    error: WritableSignal<string | null> = signal(null);

    startLoading() {
        this.error.set(null);
        this.loading.set(true);
    }

    setTotal(total: number) {
        this.total.set(total);
        this.loading.set(false);
        this.error.set(null);
    }

    setError(msg: string) {
        this.total.set(null);
        this.error.set(msg);
        this.loading.set(false);
    }
}
