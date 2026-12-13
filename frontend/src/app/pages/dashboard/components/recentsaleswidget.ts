import {Component, DestroyRef, inject, OnInit, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {CommonModule} from '@angular/common';
import {FormsModule} from '@angular/forms';
import {TableLazyLoadEvent, TableModule} from 'primeng/table';
import {SelectModule} from 'primeng/select';
import {DialogModule} from 'primeng/dialog';
import {of, Subject} from 'rxjs';
import {catchError, distinctUntilChanged, map, switchMap, tap} from 'rxjs/operators';
import {ForecastService} from '@/app/pages/service/forecast.service';
import {HttpErrorService} from '@/app/pages/service/http-error.service';
import {Forecast} from '@/app/pages/shared/models/forecast';
import {ForecastDetail} from '@/app/pages/shared/models/forecastDetail';
import {Page} from '@/app/pages/shared/models/page';
import {NextForecastsStore} from '@/app/pages/service/next-forecasts.store';

/** One row of the widget: a forecast detail together with the league and round it belongs to. */
export interface NextForecastRow extends ForecastDetail {
    leagueName: string;
    countryCode: string;
    round: number;
}

/** A choice of the minimum points dropdown. */
export interface MinPointsOption {
    label: string;
    value: number;
}

/** Lowest, highest and step of the minimum points dropdown. */
const MIN_POINTS_LOWEST = 100;
const MIN_POINTS_HIGHEST = 200;
const MIN_POINTS_STEP = 10;

/** 100, 110, ... 190, 200+: every choice is a minimum, the highest one is labeled as open-ended. */
export function minPointsOptions(lowest = MIN_POINTS_LOWEST, highest = MIN_POINTS_HIGHEST, step = MIN_POINTS_STEP): MinPointsOption[] {
    const options: MinPointsOption[] = [];
    for (let value = lowest; value <= highest; value += step) {
        options.push({ label: value === highest ? `${value}+` : `${value}`, value });
    }
    return options;
}

/**
 * Shows the forecasts of the next round of every league with at least the chosen minimum points,
 * highest total points first, paged by the API.
 */
@Component({
    standalone: true,
    selector: 'app-recent-sales-widget',
    imports: [CommonModule, FormsModule, TableModule, SelectModule, DialogModule],
    template: `<div class="card mb-8!">
        <div class="flex items-center justify-between gap-4 mb-4">
            <div class="font-semibold text-xl">Volgende voorspellingen</div>
            <p-select
                [options]="minPointsOptions"
                optionLabel="label"
                optionValue="value"
                [ngModel]="minPoints()"
                (ngModelChange)="changeMinPoints($event)"
                size="small"
                ariaLabel="Minimum aantal punten"
            />
        </div>
        @if (error()) {
            <p class="text-red-500 mb-4">{{ error() }}</p>
        }
        <p-table
            [value]="rows()"
            [lazy]="true"
            (onLazyLoad)="loadPage($event)"
            [paginator]="true"
            [rows]="pageSize"
            [first]="first()"
            [totalRecords]="totalRecords()"
            [loading]="loading()"
            responsiveLayout="scroll"
        >
            <ng-template #header>
                <tr>
                    <th>Competitie</th>
                    <th>Wedstrijd</th>
                    <th>Datum</th>
                    <th class="text-right">Punten</th>
                </tr>
            </ng-template>
            <ng-template #body let-row>
                <tr>
                    <td style="min-width: 8rem;">
                        {{ row.leagueName }}
                        <div class="text-muted-color text-sm">{{ row.countryCode }} · Ronde {{ row.round }}</div>
                    </td>
                    <td style="min-width: 12rem;">
                        @if (row.nextMatchHomeTeam === row.team) {
                            <strong>{{ row.team }}</strong> - {{ row.opponent }}
                        } @else {
                            {{ row.opponent }} - <strong>{{ row.team }}</strong>
                        }
                    </td>
                    <td style="min-width: 6rem;">{{ row.nextMatchDate | date: 'dd/MM/yyyy' }}</td>
                    <td class="text-right font-semibold whitespace-nowrap">
                        @if (row.calculationHtml) {
                            <button
                                type="button"
                                class="p-link mr-2"
                                [attr.aria-label]="'Toon scoreberekening voor ' + row.team"
                                (click)="showCalculation(row.team, row.calculationHtml)"
                            >
                                <i class="pi pi-question-circle" aria-hidden="true"></i>
                            </button>
                        }
                        {{ row.totalPoints }}
                    </td>
                </tr>
            </ng-template>
            <ng-template #emptymessage>
                <tr>
                    <td colspan="4">Geen voorspellingen van {{ minPoints() }}+ punten voor de komende wedstrijden.</td>
                </tr>
            </ng-template>
        </p-table>
        <p-dialog
            [visible]="calculationVisible()"
            (visibleChange)="calculationVisible.set($event)"
            [header]="'Scoreberekening ' + selectedCalculationTeam()"
            [modal]="true"
            [dismissableMask]="true"
            [draggable]="false"
            [resizable]="false"
            [style]="{ width: 'min(60rem, 94vw)', maxHeight: '90vh' }"
            closeAriaLabel="Sluiten"
            appendTo="body"
        >
            <div class="forecast-calculation" [innerHTML]="selectedCalculationHtml()"></div>
        </p-dialog>
    </div>`
})
export class RecentSalesWidget implements OnInit {
    readonly pageSize = 5;
    readonly minPointsOptions = minPointsOptions();
    private store = inject(NextForecastsStore);
    /** only forecasts with at least this many total points are shown; shared with the stats widget */
    minPoints = this.store.minPoints;
    /** index of the first row of the current page, so the paginator can be reset */
    first = signal(0);

    rows = signal<NextForecastRow[]>([]);
    totalRecords = signal(0);
    loading = signal(true);
    error = signal<string | undefined>(undefined);

    // score calculation popup
    calculationVisible = signal(false);
    selectedCalculationTeam = signal('');
    selectedCalculationHtml = signal('');

    private forecastService = inject(ForecastService);
    private errorService = inject(HttpErrorService);
    private destroyRef = inject(DestroyRef);
    private pageRequests = new Subject<PageRequest>();

    ngOnInit() {
        this.pageRequests
            .pipe(
                // the lazy table emits its first load twice on init: ask the API only once for the same request
                distinctUntilChanged((previous, current) => previous.page === current.page && previous.minPoints === current.minPoints),
                tap(() => {
                    this.loading.set(true);
                    this.store.startLoading();
                }),
                // a newer request cancels a pending one, so fast paging or switching never shows an older result
                switchMap(({ page, minPoints }) =>
                    this.forecastService.getNextRoundForecasts(page, this.pageSize, minPoints).pipe(
                        map((result) => ({ result, error: undefined as string | undefined })),
                        catchError((err) => of({ result: undefined, error: this.errorService.formatError(err) }))
                    )
                ),
                takeUntilDestroyed(this.destroyRef)
            )
            .subscribe(({ result, error }) => {
                this.loading.set(false);
                this.error.set(error);
                this.rows.set(result ? toRows(result) : []);
                this.totalRecords.set(result?.page.totalElements ?? 0);
                if (result) {
                    this.store.setTotal(result.page.totalElements);
                } else if (error) {
                    this.store.setError(error);
                }
            });
    }

    /** Called by the table on first render and on every page change. */
    loadPage(event: TableLazyLoadEvent) {
        const rows = event.rows ?? this.pageSize;
        const first = event.first ?? 0;
        this.first.set(first);
        this.pageRequests.next({ page: Math.floor(first / rows), minPoints: this.minPoints() });
    }

    /** Opens the popup with how the points of this forecast were calculated. */
    showCalculation(team: string, html: string) {
        this.selectedCalculationTeam.set(team);
        this.selectedCalculationHtml.set(html);
        this.calculationVisible.set(true);
    }

    /** A new minimum gives a different list: start again on the first page. */
    changeMinPoints(minPoints: number) {
        this.minPoints.set(minPoints);
        this.first.set(0);
        this.pageRequests.next({ page: 0, minPoints });
    }
}

interface PageRequest {
    page: number;
    minPoints: number;
}

/** Every forecast of the API holds exactly one detail: flatten it into a table row. */
function toRows(page: Page<Forecast>): NextForecastRow[] {
    return page.content.flatMap((forecast) =>
        forecast.forecastDetails.map((detail) => ({
            ...detail,
            leagueName: forecast.leagueName,
            countryCode: forecast.countryCode,
            round: forecast.round
        }))
    );
}
