import { Component, computed, input } from '@angular/core';
import { ForecastDetail } from './models/forecastDetail';

/**
 * The match of a forecast: the home team first, each team with its rank when known, the forecast team in bold.
 */
@Component({
    selector: 'app-forecast-match',
    standalone: true,
    template: `
        <span [class.font-bold]="home()">{{ home() ? detail().team : detail().opponent }}</span>
        @if (homeRank() != null) {
            <span class="text-muted-color"> ({{ homeRank() }})</span>
        }
        <span> - </span>
        <span [class.font-bold]="!home()">{{ home() ? detail().opponent : detail().team }}</span>
        @if (awayRank() != null) {
            <span class="text-muted-color"> ({{ awayRank() }})</span>
        }
    `
})
export class ForecastMatchComponent {
    readonly detail = input.required<ForecastDetail>();

    readonly home = computed(() => this.detail().nextMatchHomeTeam === this.detail().team);
    readonly homeRank = computed(() => (this.home() ? this.detail().teamRank : this.detail().opponentRank));
    readonly awayRank = computed(() => (this.home() ? this.detail().opponentRank : this.detail().teamRank));
}
