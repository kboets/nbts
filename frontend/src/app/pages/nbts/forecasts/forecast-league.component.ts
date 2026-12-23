import { Component, computed, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { SelectModule } from 'primeng/select';
import { ForecastDetail } from '../../shared/models/forecastDetail';
import { ForecastTableComponent } from './forecast-table.component';
import { DEFAULT_THRESHOLD, ForecastThresholdComponent, noneReachingMessage, reaching, Threshold } from './forecast-threshold.component';
import { LeagueForecasts } from './league-forecasts';

/**
 * The forecasts of the current round of one league with at least the chosen points.
 */
@Component({
    selector: 'app-forecast-league',
    standalone: true,
    imports: [FormsModule, SelectModule, ForecastTableComponent, ForecastThresholdComponent],
    template: `
        <div class="flex flex-wrap items-center justify-between gap-4 mb-4">
            <p-select
                [options]="leagueOptions()"
                optionLabel="label"
                optionValue="value"
                [ngModel]="selectedLeague()?.leagueId"
                (ngModelChange)="selectedLeagueId.set($event)"
                [filter]="true"
                filterBy="label"
                placeholder="Kies een competitie"
                styleClass="w-full md:w-80"
                ariaLabel="Competitie"
            />
            <app-forecast-threshold [(threshold)]="threshold" />
        </div>
        @if (selectedLeague(); as league) {
            @if (league.loading) {
                <p>Voorspellingen laden...</p>
            } @else if (league.message) {
                <p [class]="league.failed ? 'text-red-500' : 'text-muted-color'">{{ league.message }}</p>
            } @else {
                <div class="text-lg mb-4" data-testid="league-totals">Ronde {{ league.round }} · {{ details().length }} van {{ league.details.length }} voorspellingen</div>
                <app-forecast-table [details]="details()" [emptyMessage]="emptyMessage()" (calculation)="calculation.emit($event)" />
            }
        }
    `
})
export class ForecastLeagueComponent {
    readonly leagues = input.required<LeagueForecasts[]>();
    readonly calculation = output<ForecastDetail>();

    readonly threshold = signal<Threshold>(DEFAULT_THRESHOLD);
    readonly selectedLeagueId = signal<number | undefined>(undefined);

    readonly leagueOptions = computed(() => this.leagues().map((league) => ({ label: `${league.leagueName} (${league.countryCode})`, value: league.leagueId })));
    /** the chosen league, or the first league until one is chosen */
    readonly selectedLeague = computed<LeagueForecasts | undefined>(() => this.leagues().find((league) => league.leagueId === this.selectedLeagueId()) ?? this.leagues()[0]);
    readonly details = computed(() => reaching(this.selectedLeague()?.details ?? [], this.threshold()));
    readonly emptyMessage = computed(() => noneReachingMessage(this.threshold()));
}
