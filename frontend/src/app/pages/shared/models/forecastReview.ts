/** How the match of a forecast turned out, seen from the forecast team. */
export type MatchOutcome = 'WIN' | 'DRAW' | 'LOSS' | 'NOT_PLAYED';

/** The review of the forecast of one team: the forecast compared with the actual result of its match. */
export interface ForecastReview {
    leagueId: number;
    season: number;
    round: number;
    leagueName: string;
    countryCode: string;
    /** the id of the match, or null when the match was not found */
    matchId: number | null;
    matchDate: string | null;
    team: string;
    opponent: string;
    /** true when the team played at home */
    home: boolean;
    /** the rank of the team in the standings the forecast used, or null when unknown */
    teamRank: number | null;
    opponentRank: number | null;
    /** the total points of the forecast (own points minus the opponent's points) */
    forecastPoints: number;
    /** the goals of the team, or null when the match was not played */
    teamGoals: number | null;
    opponentGoals: number | null;
    outcome: MatchOutcome;
    /** true when the team won, false on a draw or a loss, null when the match was not played */
    success: boolean | null;
    reviewedAt: string;
}

/** How a set of reviewed forecasts turned out. */
export interface OutcomeCounts {
    reviewed: number;
    played: number;
    wins: number;
    draws: number;
    losses: number;
    notPlayed: number;
    /** wins as a percentage of the played matches, or null when none was played */
    successRate: number | null;
}

/** The reviews of one round of a league. */
export interface LeagueRoundReviews {
    leagueId: number;
    leagueName: string;
    countryCode: string;
    season: number;
    round: number;
    counts: OutcomeCounts;
    /** highest forecast points first */
    reviews: ForecastReview[];
    /** the played rounds after this one (up to the next reviewed round) without a forecast that has enough points, oldest first */
    skippedRounds: SkippedRound[];
}

/** A forecasted and played round without reviews. */
export interface SkippedRound {
    season: number;
    round: number;
}

/** One reviewed round of every league: the most recent one ({@link back} 0), or one further back in time. */
export interface RoundReviews {
    back: number;
    /** true when stepping one round further back still gives reviews */
    hasOlder: boolean;
    leagues: LeagueRoundReviews[];
}

/** How the reviews of one league (all seasons together) turned out. */
export interface LeagueSummary {
    leagueId: number;
    leagueName: string;
    countryCode: string;
    counts: OutcomeCounts;
}

/** How the reviews of a range of forecast points turned out. */
export interface PointsRangeSummary {
    minPoints: number;
    /** null for the open-ended last range */
    maxPoints: number | null;
    counts: OutcomeCounts;
}

/** How all reviewed forecasts turned out: in total, per league (ordered by name) and per range of forecast points. */
export interface ReviewSummary {
    total: OutcomeCounts;
    perLeague: LeagueSummary[];
    perPointsRange: PointsRangeSummary[];
}
