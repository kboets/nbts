import {Component, DestroyRef, inject, OnInit, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {CommonModule} from '@angular/common';
import {TableLazyLoadEvent, TableModule} from 'primeng/table';
import {of, Subject} from 'rxjs';
import {catchError, distinctUntilChanged, map, switchMap, tap} from 'rxjs/operators';
import {ForecastService} from '@/app/pages/service/forecast.service';
import {HttpErrorService} from '@/app/pages/service/http-error.service';
import {Forecast} from '@/app/pages/shared/models/forecast';
import {ForecastDetail} from '@/app/pages/shared/models/forecastDetail';
import {Page} from '@/app/pages/shared/models/page';

/** One row of the widget: a forecast detail together with the league and round it belongs to. */
export interface NextForecastRow extends ForecastDetail {
    leagueName: string;
    countryCode: string;
    round: number;
}

/** Shows the forecasts of 100+ points of the next round of every league, highest total points first, paged by the API. */
@Component({
    standalone: true,
    selector: 'app-recent-sales-widget',
    imports: [CommonModule, TableModule],
    template: `<div class="card mb-8!">
        <div class="font-semibold text-xl mb-4">Volgende voorspellingen </div>
        @if (error()) {
            <p class="text-red-500 mb-4">{{ error() }}</p>
        }
        <p-table
            [value]="rows()"
            [lazy]="true"
            (onLazyLoad)="loadPage($event)"
            [paginator]="true"
            [rows]="pageSize"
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
                    <td class="text-right font-semibold">{{ row.totalPoints }}</td>
                </tr>
            </ng-template>
            <ng-template #emptymessage>
                <tr>
                    <td colspan="4">Geen voorspellingen van {{ minPoints }}+ punten voor de komende wedstrijden.</td>
                </tr>
            </ng-template>
        </p-table>
    </div>`
})
export class RecentSalesWidget implements OnInit {
    readonly pageSize = 5;
    /** only forecasts with at least this many total points are shown */
    readonly minPoints = 100;

    rows = signal<NextForecastRow[]>([]);
    totalRecords = signal(0);
    loading = signal(true);
    error = signal<string | undefined>(undefined);

    private forecastService = inject(ForecastService);
    private errorService = inject(HttpErrorService);
    private destroyRef = inject(DestroyRef);
    private pageRequests = new Subject<number>();

    ngOnInit() {
        this.pageRequests
            .pipe(
                // the lazy table emits its first load twice on init: ask the API only once for the same page
                distinctUntilChanged(),
                tap(() => this.loading.set(true)),
                // a newer page request cancels a pending one, so fast paging never shows an older page
                switchMap((page) =>
                    this.forecastService.getNextRoundForecasts(page, this.pageSize, this.minPoints).pipe(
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
            });
    }

    /** Called by the table on first render and on every page change. */
    loadPage(event: TableLazyLoadEvent) {
        const rows = event.rows ?? this.pageSize;
        this.pageRequests.next(Math.floor((event.first ?? 0) / rows));
    }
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
