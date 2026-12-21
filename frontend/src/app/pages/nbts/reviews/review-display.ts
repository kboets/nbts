import { ForecastReview, MatchOutcome } from '../../shared/models/forecastReview';

export type TagSeverity = 'success' | 'warn' | 'danger' | 'secondary';

const OUTCOME_TAGS: Record<MatchOutcome, { label: string; severity: TagSeverity }> = {
    WIN: { label: 'Gewonnen', severity: 'success' },
    DRAW: { label: 'Gelijk', severity: 'warn' },
    LOSS: { label: 'Verloren', severity: 'danger' },
    NOT_PLAYED: { label: 'Niet gespeeld', severity: 'secondary' }
};

export function outcomeLabel(outcome: MatchOutcome): string {
    return OUTCOME_TAGS[outcome].label;
}

export function outcomeSeverity(outcome: MatchOutcome): TagSeverity {
    return OUTCOME_TAGS[outcome].severity;
}

/** the score as home goals - away goals, or empty when the match was not played */
export function score(review: ForecastReview): string {
    if (review.teamGoals === null || review.opponentGoals === null) {
        return '';
    }
    const homeGoals = review.home ? review.teamGoals : review.opponentGoals;
    const awayGoals = review.home ? review.opponentGoals : review.teamGoals;
    return `${homeGoals} - ${awayGoals}`;
}
