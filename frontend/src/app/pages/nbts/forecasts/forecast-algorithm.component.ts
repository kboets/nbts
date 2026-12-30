import { Component, input, model } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { SelectModule } from 'primeng/select';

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
    /** the names of all algorithms */
    readonly algorithms = input.required<string[]>();
    /** the name of the shown algorithm */
    readonly algorithm = model.required<string>();
}
