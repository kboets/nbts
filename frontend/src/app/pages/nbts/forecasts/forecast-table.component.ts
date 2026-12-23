import { Component, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TableModule } from 'primeng/table';
import { ForecastDetail } from '../../shared/models/forecastDetail';

/**
 * The forecasts of one league in a table: the home team first, the forecast team in bold.
 */
@Component({
    selector: 'app-forecast-table',
    standalone: true,
    imports: [CommonModule, TableModule],
    template: `
        <p-table [value]="details()" [tableStyle]="{ 'min-width': '38rem' }" size="small" [rowHover]="true">
            <ng-template #header>
                <tr>
                    <th style="width: 7rem">Datum</th>
                    <th>Wedstrijd</th>
                    <th style="width: 8rem" class="text-right!">Opbouw</th>
                    <th style="width: 7rem" class="text-right!">Punten</th>
                </tr>
            </ng-template>
            <ng-template #body let-detail>
                <tr>
                    <td>{{ detail.nextMatchDate | date: 'dd/MM/yyyy' }}</td>
                    <td>
                        @if (detail.nextMatchHomeTeam === detail.team) {
                            <span class="font-bold">{{ detail.team }}</span> - {{ detail.opponent }}
                        } @else {
                            {{ detail.opponent }} - <span class="font-bold">{{ detail.team }}</span>
                        }
                    </td>
                    <td class="text-right! text-muted-color whitespace-nowrap">{{ breakdown(detail) }}</td>
                    <td class="text-right! whitespace-nowrap">
                        @if (detail.calculationHtml) {
                            <button type="button" class="p-link mr-2" [attr.aria-label]="'Toon scoreberekening voor ' + detail.team" (click)="calculation.emit(detail)">
                                <i class="pi pi-question-circle" aria-hidden="true"></i>
                            </button>
                        }
                        {{ detail.totalPoints }}
                    </td>
                </tr>
            </ng-template>
            <ng-template #emptymessage>
                <tr>
                    <td colspan="4">{{ emptyMessage() }}</td>
                </tr>
            </ng-template>
        </p-table>
    `
})
export class ForecastTableComponent {
    readonly details = input.required<ForecastDetail[]>();
    readonly emptyMessage = input('Geen voorspellingen.');
    /** the forecast whose score calculation is asked for */
    readonly calculation = output<ForecastDetail>();

    protected readonly breakdown = breakdown;
}

/** How the total is built up: the own points minus those of the opponent, e.g. "62 - 20" or "1 + 5" (minus -5). */
export function breakdown(detail: ForecastDetail): string {
    const own = detail.totalOwnPoints;
    const opponent = detail.totalOpponentPoints;
    if (own == null || opponent == null) {
        return '';
    }
    return opponent < 0 ? `${own} + ${-opponent}` : `${own} - ${opponent}`;
}
