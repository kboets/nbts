import { Component, inject, model } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { SelectModule } from 'primeng/select';
import { ForecastService } from '../service/forecast.service';

/**
 * Shows the algorithm the forecasts are calculated with: as text, or as a choice when there is more than one.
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
    /** the names of all algorithms; empty while loading or when they cannot be loaded: only the shown one is named then */
    protected readonly algorithms = toSignal(inject(ForecastService).getAlgorithms().pipe(catchError(() => of<string[]>([]))), { initialValue: [] as string[] });
    /** the name of the shown algorithm */
    readonly algorithm = model.required<string>();
}
