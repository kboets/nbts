import {Component, computed, inject, signal} from '@angular/core';
import {HttpErrorResponse} from '@angular/common/http';
import {toObservable, toSignal} from '@angular/core/rxjs-interop';
import {combineLatest, Observable, of} from 'rxjs';
import {catchError, map, startWith, switchMap} from 'rxjs/operators';
import {DialogModule} from 'primeng/dialog';
import {TabsModule} from 'primeng/tabs';
import {DEFAULT_ALGORITHM, ForecastService} from '../../service/forecast.service';
import {LeagueService} from '../../service/league.service';
import {ForecastDetail} from '../../shared/models/forecastDetail';
import {League} from '../../shared/models/league';
import {ForecastAlgorithmComponent} from './forecast-algorithm.component';
import {ForecastAllLeaguesComponent} from './forecast-all-leagues.component';
import {ForecastLeagueComponent} from './forecast-league.component';
import {LeagueForecasts} from './league-forecasts';

interface ForecastsState {
    loading: boolean;
    leagues: LeagueForecasts[];
    error?: string;
}

/**
 * The forecasts of the current round: of all leagues together, or of one league from a chosen number of points.
 * The forecasts are loaded once per chosen algorithm, per league, and shared by both tabs.
 */
@Component({
    selector: 'app-forecasts',
    standalone: true,
    imports: [TabsModule, DialogModule, ForecastAlgorithmComponent, ForecastAllLeaguesComponent, ForecastLeagueComponent],
    templateUrl: './forecasts.component.html'
})
export class ForecastsComponent {
    private leagueService = inject(LeagueService);
    private forecastService = inject(ForecastService);

    /** the algorithm whose forecasts are shown */
    readonly algorithm = signal(DEFAULT_ALGORITHM);
    /** all algorithms; empty while loading or when they cannot be loaded: the forecasts of the default one are shown then */
    readonly algorithms = toSignal(this.forecastService.getAlgorithms().pipe(catchError(() => of<string[]>([]))), { initialValue: [] as string[] });
    private readonly algorithm$ = toObservable(this.algorithm);

    private readonly state = toSignal(
        this.leagueService.getCurrentLeagues().pipe(
            // every league shows up right away and fills in when its own forecasts are loaded
            switchMap((leagues) => (leagues.length === 0 ? of([]) : this.algorithm$.pipe(
                switchMap((algorithm) => combineLatest(sortByName(leagues)
                    .map((league) => this.loadLeague(league, algorithm))))))),
            map((leagues): ForecastsState => ({ loading: false, leagues })),
            catchError((error: HttpErrorResponse) => of<ForecastsState>({ loading: false, leagues: [], error: `Competities konden niet geladen worden (${describeError(error)})` }))
        ),
        { initialValue: { loading: true, leagues: [] } as ForecastsState }
    );

    readonly loading = computed(() => this.state().loading);
    readonly error = computed(() => this.state().error);
    /** the followed leagues, ordered by name */
    readonly leagues = computed(() => this.state().leagues);

    // score calculation popup
    readonly calculationVisible = signal(false);
    readonly selectedCalculation = signal<ForecastDetail | undefined>(undefined);

    showCalculation(detail: ForecastDetail) {
        this.selectedCalculation.set(detail);
        this.calculationVisible.set(true);
    }

    private loadLeague(league: League, algorithm: string): Observable<LeagueForecasts> {
        const season = Number(league.season);
        const base: LeagueForecasts = {
            leagueId: league.leagueId,
            leagueName: league.name,
            countryCode: league.countryCode,
            season: league.season,
            loading: false,
            details: []
        };

        return this.forecastService.getCurrentRound(league.leagueId, season).pipe(
            switchMap((round) =>
                this.forecastService.getForecasts(league.leagueId, round, season, algorithm)
                    .pipe(
                        map((forecasts): LeagueForecasts => {
                            const details = forecasts
                                .flatMap((forecast) => forecast.forecastDetails)
                                .sort((first, second) => second.totalPoints - first.totalPoints);
                            // the forecast of this round may not be calculated yet: keep the league and say so
                            return { ...base, round, details, message: details.length === 0 ? noForecastsMessage(round) : undefined };
                        }),
                    catchError((error: HttpErrorResponse) =>
                        of<LeagueForecasts>({ ...base, round, failed: true, message: `Voorspellingen konden niet geladen worden (${describeError(error)})` })
                    ),
                    startWith<LeagueForecasts>({ ...base, round, loading: true })
                )
            ),
            catchError((error: HttpErrorResponse) =>
                // no current round yet (e.g. a new league without results): there can be no forecast either
                of<LeagueForecasts>(
                    error?.status === 404
                        ? { ...base, message: noForecastsMessage(undefined) }
                        : { ...base, failed: true, message: `Huidige ronde kon niet geladen worden (${describeError(error)})` }
                )
            ),
            startWith<LeagueForecasts>({ ...base, loading: true })
        );
    }
}

/** Message for a league without forecasts: they are calculated shortly before a round starts. */
export function noForecastsMessage(round: number | undefined): string {
    return round !== undefined
        ? `Nog geen voorspellingen beschikbaar voor ronde ${round}.`
        : 'Nog geen voorspellingen beschikbaar: de huidige ronde is nog niet gekend.';
}

function sortByName(leagues: League[]): League[] {
    return [...leagues].sort((first, second) => first.name.localeCompare(second.name));
}

function describeError(error: HttpErrorResponse): string {
    return error?.status ? `fout ${error.status}` : (error?.message ?? String(error));
}
