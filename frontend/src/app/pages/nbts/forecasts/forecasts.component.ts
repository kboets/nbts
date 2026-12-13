import {Component, computed, effect, inject, OnInit, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {CommonModule} from '@angular/common';
import {ConfirmationService, MessageService, TreeNode} from 'primeng/api';
import {TabsModule} from 'primeng/tabs';
import {TableModule} from 'primeng/table';
import {AutoCompleteModule} from 'primeng/autocomplete';
import {TagModule} from 'primeng/tag';
import {DataViewModule} from 'primeng/dataview';
import {ButtonModule} from 'primeng/button';
import {ToastModule} from 'primeng/toast';
import {TreeTableModule} from 'primeng/treetable';
import {DialogModule} from 'primeng/dialog';
import {LeagueService} from '../../service/league.service';
import {ForecastService} from '../../service/forecast.service';
import {League} from '../../shared/models/league';
import {ForecastDetail} from '../../shared/models/forecastDetail';

interface ForecastTreeRow {
    /** a row that only holds a message (loading, no forecasts, error) over the full width */
    isMessage?: boolean;
    league: League | null;
    name: string;
    round: number | null;
    team: string;
    nextMatchHomeTeam: string;
    opponent: string;
    nextMatchDate: string;
    teamScore: number | null;
    opponentRankScore: number | null;
    totalOwnPoints: number | null;
    totalOpponentPoints: number | null;
    totalPoints: number | null;
    calculationHtml: string;
}

@Component({
    selector: 'app-forecasts',
    standalone: true,
    imports: [TabsModule, AutoCompleteModule, FormsModule, DataViewModule, ButtonModule, TagModule, CommonModule, ToastModule, TableModule, TreeTableModule, DialogModule],
    providers: [MessageService, ConfirmationService],
    templateUrl: './forecasts.component.html'
})
export class ForecastsComponent implements OnInit {

    // services
    private leaguesService = inject(LeagueService);
    private forecastService = inject(ForecastService);

    // persisted current leagues
    public selectedLeagues = signal<League[]>([]);
    public selectedLeaguesError = signal<string | null>(null);
    public leaguesLoaded = signal(false);
    public calculationVisible = false;
    public selectedCalculationHtml = '';
    public selectedCalculationTeam = '';

    // data for the forecast in each round in the league tab
    public selectedRound = signal<number | undefined>(undefined);
    public forecastsForLeagueAndRound = this.forecastService.forecasts;
    public forecastsForLeagueAndRoundError = this.forecastService.forecastsError;
    private forecastRoundByLeague = signal<Record<string, number>>({});
    private forecastDetailsByLeague = signal<Record<string, ForecastDetail[]>>({});
    private forecastLoading = signal<Set<string>>(new Set());
    private forecastErrors = signal<Record<string, string>>({});
    /** leagues whose forecasts are shown; empty at start, so the page opens with only the leagues */
    private expandedForecastKeys = signal<Set<string>>(new Set());
    private requestedLeagueKeys = new Set<string>();

    // data for the tree map of the leagues in the country tab
    public treeMapForecastData = computed<TreeNode<ForecastTreeRow>[]>(() => {
        const detailsByLeague = this.forecastDetailsByLeague();
        const roundsByLeague = this.forecastRoundByLeague();
        const loading = this.forecastLoading();
        const errors = this.forecastErrors();
        const expandedKeys = this.expandedForecastKeys();

        return (this.selectedLeagues() ?? []).map(league => {
            const key = this.getLeagueKey(league);
            const details = detailsByLeague[key];
            let children: TreeNode<ForecastTreeRow>[] | undefined;

            if (loading.has(key)) {
                children = [this.createMessageNode(key, 'Voorspellingen laden...')];
            } else if (errors[key]) {
                children = [this.createMessageNode(key, errors[key])];
            } else if (details?.length === 0) {
                // the forecast of this round has not been calculated yet: keep the league and say so
                children = [this.createMessageNode(key, noForecastsMessage(roundsByLeague[key]))];
            } else if (details) {
                children = details.map((detail, index) => ({
                    key: `${key}-${index}`,
                    data: {
                        league: null,
                        name: '',
                        round: null,
                        team: detail.team,
                        nextMatchHomeTeam: detail.nextMatchHomeTeam,
                        opponent: detail.opponent,
                        nextMatchDate: detail.nextMatchDate,
                        teamScore: detail.teamScore ?? null,
                        opponentRankScore: detail.opponentRankScore ?? null,
                        totalOwnPoints: detail.totalOwnPoints ?? null,
                        totalOpponentPoints: detail.totalOpponentPoints ?? null,
                        totalPoints: detail.totalPoints,
                        calculationHtml: detail.calculationHtml ?? ''
                    },
                    leaf: true
                }));
            }

            return {
                key,
                data: {
                    league,
                    name: league.name,
                    round: roundsByLeague[key] ?? null,
                    team: '',
                    nextMatchHomeTeam: '',
                    opponent: '',
                    nextMatchDate: '',
                    teamScore: null,
                    opponentRankScore: null,
                    totalOwnPoints: null,
                    totalOpponentPoints: null,
                    totalPoints: null,
                    calculationHtml: ''
                },
                children,
                leaf: false,
                expanded: expandedKeys.has(key)
            };
        }).filter(node => !!node.children?.length);
    });
    public allForecastsExpanded = computed(() => {
        const nodes = this.treeMapForecastData();
        return nodes.length > 0 && nodes.every(node => node.expanded === true);
    });

    constructor() {
        effect(() => {
            for (const league of this.selectedLeagues() ?? []) {
                this.loadForecastsForLeague(league);
            }
        });
    }

    ngOnInit(): void {
        this.leaguesService.getCurrentLeagues().subscribe({
            next: leagues => {
                this.selectedLeagues.set(leagues);
                this.leaguesLoaded.set(true);
            },
            error: error => this.selectedLeaguesError.set(`Competities konden niet geladen worden (${describeError(error)})`)
        });
    }

    showCalculation(team: string, html: string) {
        this.selectedCalculationTeam = team;
        this.selectedCalculationHtml = html;
        this.calculationVisible = true;
    }

    toggleAllForecasts() {
        if (this.allForecastsExpanded()) {
            this.expandedForecastKeys.set(new Set());
        } else {
            this.expandedForecastKeys.set(new Set(this.selectedLeagues().map(league => this.getLeagueKey(league))));
        }
    }

    toggleForecasts(node: TreeNode<ForecastTreeRow>) {
        const key = node.key;
        if (!key) {
            return;
        }
        this.expandedForecastKeys.update(keys => {
            const next = new Set(keys);
            if (next.has(key)) {
                next.delete(key);
            } else {
                next.add(key);
            }
            return next;
        });
    }

    private loadForecastsForLeague(league: League) {
        const key = this.getLeagueKey(league);
        if (this.requestedLeagueKeys.has(key)) {
            return;
        }

        this.requestedLeagueKeys.add(key);
        this.forecastLoading.update(keys => new Set(keys).add(key));
        const season = Number(league.season);

        this.forecastService.getCurrentRound(league.leagueId, season).subscribe({
            next: currentRound => {
                this.forecastRoundByLeague.update(rounds => ({...rounds, [key]: currentRound}));
                this.forecastService.selectLeagueForForecast(league.leagueId);
                this.forecastService.selectRoundForForecast(currentRound);
                this.forecastService.selectSeasonForForecast(season);
                this.selectedRound.set(currentRound);

                this.forecastService.getForecasts(league.leagueId, currentRound, season).subscribe({
                    next: forecasts => {
                        const details = forecasts
                            .flatMap(forecast => forecast.forecastDetails)
                            .sort((first, second) => second.totalPoints - first.totalPoints);
                        this.forecastDetailsByLeague.update(allDetails => ({...allDetails, [key]: details}));
                        this.finishForecastRequest(key);
                    },
                    error: error => {
                        this.failForecastRequest(key, `Voorspellingen konden niet geladen worden (${describeError(error)})`);
                    }
                });
            },
            error: error => {
                // no current round yet (e.g. a new league without results): there can be no forecast either
                const message = error?.status === 404
                    ? noForecastsMessage(undefined)
                    : `Huidige ronde kon niet geladen worden (${describeError(error)})`;
                this.failForecastRequest(key, message);
            }
        });
    }

    private finishForecastRequest(key: string) {
        this.forecastLoading.update(keys => {
            const next = new Set(keys);
            next.delete(key);
            return next;
        });
    }

    private failForecastRequest(key: string, message: string) {
        this.finishForecastRequest(key);
        this.requestedLeagueKeys.delete(key);
        this.forecastErrors.update(errors => ({...errors, [key]: message}));
    }

    private getLeagueKey(league: League): string {
        return `${league.leagueId}-${league.season}`;
    }

    private createMessageNode(key: string, message: string): TreeNode<ForecastTreeRow> {
        return {
            key: `${key}-message`,
            data: {
                isMessage: true,
                league: null,
                name: message,
                round: null,
                team: '',
                nextMatchHomeTeam: '',
                opponent: '',
                nextMatchDate: '',
                teamScore: null,
                opponentRankScore: null,
                totalOwnPoints: null,
                totalOpponentPoints: null,
                totalPoints: null,
                calculationHtml: ''
            },
            leaf: true
        };
    }
}

/** Message for a league without forecasts: they are calculated shortly before a round starts. */
export function noForecastsMessage(round: number | undefined): string {
    return round !== undefined
        ? `Nog geen voorspellingen beschikbaar voor ronde ${round}.`
        : 'Nog geen voorspellingen beschikbaar: de huidige ronde is nog niet gekend.';
}

function describeError(error: any): string {
    return error?.status ? `fout ${error.status}` : (error?.message ?? String(error));
}
