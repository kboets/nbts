import { Component, inject, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { LeagueStore } from '../../service/league.store';
import { AdminService } from '../../service/admin.service';
import { NextForecastsStore } from '../../service/next-forecasts.store';

/** Daily number of calls allowed by the RapidAPI subscription (nbts.rapidApi.daily-limit in the API). */
export const DAILY_API_CALL_LIMIT = 100;

/**
 * API calls a selected league costs per day: the current round, the fixtures and the standings.
 * A match day can cost a few more, when results with overdue matches are fetched again.
 */
export const API_CALLS_PER_LEAGUE = 3;

/** How many more leagues fit in the daily API budget next to the leagues already selected. */
export function leaguesLeft(selectedLeagues: number, dailyLimit = DAILY_API_CALL_LIMIT, callsPerLeague = API_CALLS_PER_LEAGUE): number {
    return Math.max(0, Math.floor((dailyLimit - selectedLeagues * callsPerLeague) / callsPerLeague));
}

@Component({
    standalone: true,
    selector: 'app-stats-widget',
    imports: [CommonModule],
    template: `<div class="col-span-12 lg:col-span-6 xl:col-span-3">
            <div class="card mb-0">
                <div class="flex justify-between mb-4">
                    <div>
                        <span class="block text-muted-color font-medium mb-4">Geselecteerde competities</span>
                        <ng-container *ngIf="leagueStore.loading(); else notLoading">
                            <div class="text-surface-900 dark:text-surface-0 font-medium text-xl">Loading…</div>
                        </ng-container>
                        <ng-template #notLoading>
                            <div *ngIf="leagueStore.error() as err" class="text-surface-900 dark:text-surface-0 font-medium text-sm text-red-600">{{ err }}</div>
                            <div *ngIf="!leagueStore.error()" class="text-surface-900 dark:text-surface-0 font-medium text-xl">{{ (leagueStore.selectedLeagues() || []).length }}</div>
                        </ng-template>
                    </div>
                    <div class="flex items-center justify-center bg-blue-100 dark:bg-blue-400/10 rounded-border" style="width: 2.5rem; height: 2.5rem">
                        <i class="fa-solid fa-baseball text-xl!"></i>
                    </div>
                </div>
                @if (!leagueStore.loading() && !leagueStore.error()) {
                    <span [title]="leaguesLeftExplanation" class="cursor-help">
                        <span [ngClass]="getLeaguesLeftClass()" class="font-medium">{{ getLeaguesLeft() }} </span>
                        <span class="text-muted-color">nog te selecteren</span>
                    </span>
                }
            </div>
        </div>
        <div class="col-span-12 lg:col-span-6 xl:col-span-3">
            <div class="card mb-0">
                <div class="flex justify-between mb-4">
                    <div>
                        <span class="block text-muted-color font-medium mb-4">Gemaakte rapidApi calls:</span>
                        <div *ngIf="apiCounterError() as err" class="text-surface-900 dark:text-surface-0 font-medium text-sm text-red-600">{{ err }}</div>
                        <div *ngIf="!apiCounterError()" class="text-surface-900 dark:text-surface-0 font-medium text-xl">{{ apiCounter() }}</div>
                    </div>
                    <div class="flex items-center justify-center bg-orange-100 dark:bg-orange-400/10 rounded-border" style="width: 2.5rem; height: 2.5rem">
                        <i class="pi pi-dollar text-orange-500 text-xl!"></i>
                    </div>
                </div>
                <span [ngClass]="getApiCallsLeftClass()" class="font-medium">{{ getApiCallsLeft() }} </span>
                <span class="text-muted-color">over</span>
            </div>
        </div>
        <div class="col-span-12 lg:col-span-6 xl:col-span-3">
            <div class="card mb-0">
                <div class="flex justify-between mb-4">
                    <div>
                        <span class="block text-muted-color font-medium mb-4">Aantal voorspellingen</span>
                        @if (nextForecastsStore.error(); as err) {
                            <div class="text-surface-900 dark:text-surface-0 font-medium text-sm text-red-600">{{ err }}</div>
                        } @else if (nextForecastsStore.total() === null) {
                            <div class="text-surface-900 dark:text-surface-0 font-medium text-xl">Loading…</div>
                        } @else {
                            <div class="text-surface-900 dark:text-surface-0 font-medium text-xl">{{ nextForecastsStore.total() }}</div>
                        }
                    </div>
                    <div class="flex items-center justify-center bg-cyan-100 dark:bg-cyan-400/10 rounded-border" style="width: 2.5rem; height: 2.5rem">
                        <i class="pi pi-chart-bar text-cyan-500 text-xl!"></i>
                    </div>
                </div>
                <span class="text-primary font-medium">{{ nextForecastsStore.minPoints() }}+ </span>
                <span class="text-muted-color">punten, komende wedstrijden</span>
            </div>
        </div>
        <div class="col-span-12 lg:col-span-6 xl:col-span-3">
            <div class="card mb-0">
                <div class="flex justify-between mb-4">
                    <div>
                        <span class="block text-muted-color font-medium mb-4">Comments</span>
                        <div class="text-surface-900 dark:text-surface-0 font-medium text-xl">152 Unread</div>
                    </div>
                    <div class="flex items-center justify-center bg-purple-100 dark:bg-purple-400/10 rounded-border" style="width: 2.5rem; height: 2.5rem">
                        <i class="pi pi-comment text-purple-500 text-xl!"></i>
                    </div>
                </div>
                <span class="text-primary font-medium">85 </span>
                <span class="text-muted-color">responded</span>
            </div>
        </div>`
})
export class StatsWidget implements OnInit {
    public leagueStore: LeagueStore = inject(LeagueStore);
    public adminService: AdminService = inject(AdminService);
    /** filled by the forecasts widget with the number of forecasts that reach its minimum points */
    public nextForecastsStore: NextForecastsStore = inject(NextForecastsStore);
    private max = DAILY_API_CALL_LIMIT;
    readonly leaguesLeftExplanation =
        `Een competitie kost ongeveer ${API_CALLS_PER_LEAGUE} API-calls per dag (ronde, uitslagen en klassement), ` +
        `met een maximum van ${DAILY_API_CALL_LIMIT} calls per dag.`;
    apiCounter = this.adminService.apiCounter;
    apiCounterError = this.adminService.apiCounterError;

    ngOnInit(): void {
        this.adminService.refreshApiCounter();
    }

    getApiCallsLeft(): number {
        if (this.apiCounterError()) {
            return 100;
        }
        const counter = this.apiCounter();
        return this.max - counter;
    }

    getLeaguesLeft(): number {
        return leaguesLeft((this.leagueStore.selectedLeagues() || []).length);
    }

    /** Red when no league fits anymore, orange when only a few still fit. */
    getLeaguesLeftClass(): string {
        const left = this.getLeaguesLeft();
        if (left === 0) {
            return 'text-red-500';
        }
        if (left <= 3) {
            return 'text-orange-500';
        }
        return 'text-green-500';
    }

    getApiCallsLeftClass(): string {
        if (this.apiCounterError()) {
            return 'text-primary';
        }

        const counter = this.apiCounter();

        if (counter > 90) {
            return 'text-red-500';
        }

        if (counter > 80) {
            return 'text-orange-500';
        }

        return 'text-green-500';
    }
}
