import { ForecastDetail } from '../../shared/models/forecastDetail';

/** The forecasts of the current round of one league. */
export interface LeagueForecasts {
    leagueId: number;
    leagueName: string;
    countryCode: string;
    season: string;
    /** the current round, or undefined while it is loading or not known yet */
    round?: number;
    loading: boolean;
    /** why there are no forecasts to show */
    message?: string;
    /** the message is a failure, not just forecasts that are not calculated yet */
    failed?: boolean;
    /** highest total points first */
    details: ForecastDetail[];
}
