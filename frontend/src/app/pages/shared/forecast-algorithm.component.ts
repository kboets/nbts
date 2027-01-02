import { Component, effect, inject, model, signal, untracked } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { of } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { SelectModule } from 'primeng/select';
import { DEFAULT_ALGORITHM, ForecastService } from '../service/forecast.service';

/**
 * Shows the algorithm the forecasts are calculated with: as text, or as a choice when there is more than one.
 * An algorithm that does not exist (anymore) is replaced by one that does.
 */
@Component({
    selector: 'app-forecast-algorithm',
    standalone: true,
    imports: [FormsModule, SelectModule],
    template: `
        <div class="flex items-center gap-2">
            <span>Algoritme</span>
            @if (algorithms().length > 1) {
                <p-select [options]="algorithms()" [ngModel]="algorithm()" (ngModelChange)="algorithm.set($event)" styleClass="w-48" ariaLabel="Algoritme" />
            } @else {
                <span class="font-semibold" data-testid="algorithm">{{ algorithm() }}</span>
            }
        </div>
    `
})
export class ForecastAlgorithmComponent {
    private forecastService = inject(ForecastService);
    private readonly reloads = signal(0);

    /** the names of all algorithms; empty while loading or when they cannot be loaded: only the shown one is named then */
    readonly algorithms = toSignal(toObservable(this.reloads).pipe(switchMap(() => this.forecastService.getAlgorithms().pipe(catchError(() => of<string[]>([]))))), { initialValue: [] as string[] });
    /** the name of the shown algorithm */
    readonly algorithm = model.required<string>();

    constructor() {
        effect(() => {
            const names = this.algorithms();
            if (names.length > 0 && !names.includes(untracked(this.algorithm))) {
                this.algorithm.set(names.includes(DEFAULT_ALGORITHM) ? DEFAULT_ALGORITHM : names[0]);
            }
        });
    }

    /** loads the names again, after an algorithm is added or deleted */
    reload() {
        this.reloads.update((reloads) => reloads + 1);
    }
}
