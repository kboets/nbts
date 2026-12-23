import {Component, computed, input, output, signal} from '@angular/core';
import {ForecastDetail} from '../../shared/models/forecastDetail';
import {ForecastTableComponent} from './forecast-table.component';
import {DEFAULT_THRESHOLD, ForecastThresholdComponent, noneReachingMessage, reaching, Threshold} from './forecast-threshold.component';
import {LeagueForecasts} from './league-forecasts';

/**
 * The forecasts of the current round of every league with at least the chosen points, in a table per league.
 */
@Component({
    selector: 'app-forecast-all-leagues',
    standalone: true,
    imports: [ForecastTableComponent, ForecastThresholdComponent],
    template: `
        <div class="flex flex-wrap items-center justify-between gap-4 mb-6">
            <div class="text-lg" data-testid="totals">{{ totals().shown }} van {{ totals().all }} voorspellingen</div>
            <app-forecast-threshold [(threshold)]="threshold" />
        </div>
        <div class="flex flex-col gap-8">
            @for (league of shownLeagues(); track league.leagueId) {
                <section data-testid="league">
                    <div class="flex flex-wrap items-baseline justify-between gap-2 mb-2">
                        <div class="font-semibold text-xl">
                            {{ league.leagueName }}
                            <span class="text-muted-color font-normal text-base">
                                ({{ league.countryCode }})
                                @if (league.round !== undefined) {
                                    · ronde {{ league.round }}
                                }
                                · seizoen {{ league.season }}
                            </span>
                        </div>
                        @if (league.details.length > 0) {
                            <div class="text-base">{{ league.shown.length }} van {{ league.details.length }}</div>
                        }
                    </div>
                    @if (league.loading) {
                        <p>Voorspellingen laden...</p>
                    } @else if (league.message) {
                        <p [class]="league.failed ? 'text-red-500' : 'text-muted-color'">{{ league.message }}</p>
                    } @else if (league.shown.length === 0) {
                        <p class="text-muted-color">{{ noneMessage() }}</p>
                    } @else {
                        <app-forecast-table [details]="league.shown" (calculation)="calculation.emit($event)" />
                    }
                </section>
            }
        </div>
    `
})
export class ForecastAllLeaguesComponent {
    readonly leagues = input.required<LeagueForecasts[]>();
    readonly calculation = output<ForecastDetail>();

    readonly threshold = signal<Threshold>(DEFAULT_THRESHOLD);

    /** every league, also those without a forecast that reaches the threshold */
    readonly shownLeagues = computed(() => this.leagues()
        .map((league) => ({ ...league, shown: reaching(league.details, this.threshold()) })));
    readonly totals = computed(() =>
        this.shownLeagues()
            .reduce((sum, league) => ({ shown: sum.shown + league.shown.length, all: sum.all + league.details.length }), { shown: 0, all: 0 })
    );
    readonly noneMessage = computed(() => noneReachingMessage(this.threshold()));
}
