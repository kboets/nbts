import { Component, computed, input } from '@angular/core';
import { ForecastReview } from '../../shared/models/forecastReview';

/**
 * The match of a review as it was played: the home team first, each team with its rank, the forecast team in bold.
 */
@Component({
    selector: 'app-review-match',
    standalone: true,
    template: `
        <span [class.font-semibold]="review().home">{{ homeTeam() }}</span>
        @if (homeRank() !== null) {
            <span class="text-muted-color"> ({{ homeRank() }})</span>
        }
        <span> - </span>
        <span [class.font-semibold]="!review().home">{{ awayTeam() }}</span>
        @if (awayRank() !== null) {
            <span class="text-muted-color"> ({{ awayRank() }})</span>
        }
    `
})
export class ReviewMatchComponent {
    readonly review = input.required<ForecastReview>();

    readonly homeTeam = computed(() => (this.review().home ? this.review().team : this.review().opponent));
    readonly awayTeam = computed(() => (this.review().home ? this.review().opponent : this.review().team));
    readonly homeRank = computed(() => (this.review().home ? this.review().teamRank : this.review().opponentRank));
    readonly awayRank = computed(() => (this.review().home ? this.review().opponentRank : this.review().teamRank));
}
