export interface ForecastDetail {
    nextMatchDate: string;
    nextMatchHomeTeam: string;
    team: string;
    opponent: string;
    teamScore?: number;
    opponentRankScore?: number;
    totalOwnPoints?: number;
    totalOpponentPoints?: number | null;
    totalPoints: number;
    calculationHtml?: string;
    /** rank of the team in the round of the match; missing when it is not known */
    teamRank?: number | null;
    /** rank of the opponent in the round of the match; missing when it is not known */
    opponentRank?: number | null;
}
