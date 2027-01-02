/** The points an algorithm awards; a negative number deducts points. */
export interface ForecastAlgorithm {
    name: string;
    homeMatch: MatchPoints;
    awayMatch: MatchPoints;
    nextMatch: { home: number; away: number };
    /** added when the match was won, deducted when it was lost */
    booster: { firstMatch: number; secondMatch: number };
}

export interface MatchPoints {
    win: number;
    draw: number;
    loss: number;
}
