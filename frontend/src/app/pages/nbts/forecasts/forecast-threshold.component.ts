import {Component, computed, model, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {ButtonModule} from 'primeng/button';
import {SelectModule} from 'primeng/select';
import {ForecastDetail} from '../../shared/models/forecastDetail';
import {minPointsOptions} from '../../shared/min-points-options';
import {NEXT_FORECASTS_DEFAULT_MIN_POINTS} from "@/app/pages/service/next-forecasts.store";

/** The chosen minimum points, or null for all forecasts. */
export type Threshold = number | null;

/** the same default as the dashboard */
export const DEFAULT_THRESHOLD: Threshold = NEXT_FORECASTS_DEFAULT_MIN_POINTS;

/** The forecasts that reach the threshold. */
export function reaching(details: ForecastDetail[], threshold: Threshold): ForecastDetail[] {
    return threshold === null ? details : details.filter((detail) => detail.totalPoints >= threshold);
}

/** Message for when no forecast reaches the threshold. */
export function noneReachingMessage(threshold: Threshold): string {
    return threshold === null ? 'Geen voorspellingen voor deze ronde.' : `Geen voorspellingen met minstens ${threshold} punten voor deze ronde.`;
}

/**
 * Chooses the minimum points of the shown forecasts, with a button to show them all and to go back to the last minimum.
 */
@Component({
    selector: 'app-forecast-threshold',
    standalone: true,
    imports: [FormsModule, ButtonModule, SelectModule],
    template: `
        <div class="flex items-center gap-2">
            <span>Minimum punten</span>
            <p-select
                [options]="options"
                optionLabel="label"
                optionValue="value"
                [ngModel]="threshold()"
                (ngModelChange)="choose($event)"
                placeholder="Alles"
                styleClass="w-28"
                ariaLabel="Minimum aantal punten"
            />
            <p-button [label]="buttonLabel()" [outlined]="true" (onClick)="toggleAll()" />
        </div>
    `
})
export class ForecastThresholdComponent {
    readonly threshold = model<Threshold>(DEFAULT_THRESHOLD);

    protected readonly options = minPointsOptions();
    /** the minimum to go back to after showing all */
    private readonly lastMinimum = signal(NEXT_FORECASTS_DEFAULT_MIN_POINTS);
    protected readonly buttonLabel = computed(() => (this.threshold() === null ? `Toon vanaf ${this.lastMinimum()}` : 'Toon alles'));

    choose(minPoints: number) {
        this.lastMinimum.set(minPoints);
        this.threshold.set(minPoints);
    }

    toggleAll() {
        this.threshold.set(this.threshold() === null ? this.lastMinimum() : null);
    }
}
