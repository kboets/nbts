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
}
