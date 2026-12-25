import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { RecentSalesWidget } from './recentsaleswidget';
import { minPointsOptions } from '../../shared/min-points-options';
import { ForecastService } from '../../service/forecast.service';
import { NextForecastsStore } from '../../service/next-forecasts.store';
import { Page } from '../../shared/models/page';
import { Forecast } from '../../shared/models/forecast';

describe('RecentSalesWidget next round forecasts', () => {
    const page: Page<Forecast> = {
        content: [
            {
                leagueName: 'Jupiler Pro League', countryCode: 'BE', round: 12,
                forecastDetails: [{ team: 'Gent', opponent: 'SK Beveren', teamRank: 3, opponentRank: 14, nextMatchHomeTeam: 'SK Beveren',
                    nextMatchDate: '2026-12-20', totalPoints: 137, calculationHtml: '<p>Calculation Gent</p>' }]
            },
            {
                leagueName: 'Eredivisie', countryCode: 'NL', round: 15,
                forecastDetails: [{ team: 'Ajax', opponent: 'PSV', nextMatchHomeTeam: 'Ajax',
                    nextMatchDate: '2026-12-21', totalPoints: 90 }]
            }
        ],
        page: { size: 5, number: 0, totalElements: 12, totalPages: 3 }
    };

    async function render(forecastService: Partial<ForecastService>) {
        await TestBed.configureTestingModule({
            imports: [RecentSalesWidget],
            providers: [provideZonelessChangeDetection(), { provide: ForecastService, useValue: forecastService }]
        }).compileComponents();
        const fixture = TestBed.createComponent(RecentSalesWidget);
        fixture.detectChanges();
        await fixture.whenStable();
        fixture.detectChanges();
        return fixture;
    }

    it('loads the first page and shows every forecast with league, match, date and points', async () => {
        const getNextRoundForecasts = jasmine.createSpy('getNextRoundForecasts').and.returnValue(of(page));
        const fixture = await render({ getNextRoundForecasts });

        expect(getNextRoundForecasts).toHaveBeenCalledOnceWith(0, 5, 160);
        expect(fixture.componentInstance.loading()).toBeFalse();
        const rows = Array.from(fixture.nativeElement.querySelectorAll('tbody tr') as NodeListOf<HTMLTableRowElement>);
        expect(rows.length).toBe(2);
        expect(rows[0].cells[0].textContent).toContain('Jupiler Pro League');
        expect(rows[0].cells[0].textContent).toContain('Ronde 12');
        // away team: home team first, forecast team in bold
        expect(rows[0].cells[1].textContent?.replace(/\s+/g, ' ').trim()).toBe('SK Beveren (14) - Gent (3)');
        expect(rows[0].cells[1].querySelector('.font-bold')?.textContent).toBe('Gent');
        expect(rows[0].cells[2].textContent?.trim()).toBe('20/12/2026');
        expect(rows[0].cells[3].textContent?.trim()).toBe('137');
        expect(rows[1].cells[1].querySelector('.font-bold')?.textContent).toBe('Ajax');
        expect(fixture.componentInstance.totalRecords()).toBe(12);
        // the total is shared with the stats widget
        expect(TestBed.inject(NextForecastsStore).total()).toBe(12);
    });

    it('asks the API for the page that the paginator selects', async () => {
        const getNextRoundForecasts = jasmine.createSpy('getNextRoundForecasts').and.returnValue(of(page));
        const fixture = await render({ getNextRoundForecasts });

        fixture.componentInstance.loadPage({ first: 10, rows: 5 });

        expect(getNextRoundForecasts).toHaveBeenCalledWith(2, 5, 160);
    });

    it('shows the error and an empty table when the API fails', async () => {
        const getNextRoundForecasts = jasmine.createSpy('getNextRoundForecasts')
            .and.returnValue(throwError(() => new HttpErrorResponse({ status: 500, statusText: 'Server Error' })));
        const fixture = await render({ getNextRoundForecasts });

        expect(fixture.nativeElement.textContent).toContain('Server returned code: 500');
        expect(fixture.nativeElement.textContent).toContain('Geen voorspellingen van 160+ punten voor de komende wedstrijden.');
        expect(TestBed.inject(NextForecastsStore).error()).toContain('Server returned code: 500');
        expect(TestBed.inject(NextForecastsStore).total()).toBeNull();
    });

    it('opens the score calculation of a forecast from its question mark', async () => {
        const getNextRoundForecasts = jasmine.createSpy('getNextRoundForecasts').and.returnValue(of(page));
        const fixture = await render({ getNextRoundForecasts });

        // only the forecast that has a calculation gets a question mark
        const buttons = fixture.nativeElement.querySelectorAll('button[aria-label^="Toon scoreberekening"]') as NodeListOf<HTMLButtonElement>;
        expect(buttons.length).toBe(1);
        expect(buttons[0].getAttribute('aria-label')).toBe('Toon scoreberekening voor Gent');
        expect(document.body.textContent).not.toContain('Calculation Gent');

        buttons[0].click();
        fixture.detectChanges();
        await fixture.whenStable();

        expect(fixture.componentInstance.calculationVisible()).toBeTrue();
        expect(document.body.textContent).toContain('Scoreberekening Gent');
        expect(document.body.textContent).toContain('Calculation Gent');
    });

    it('offers a minimum from 100 to 200+ in steps of 10, with 160 selected by default', async () => {
        const getNextRoundForecasts = jasmine.createSpy('getNextRoundForecasts').and.returnValue(of(page));
        const fixture = await render({ getNextRoundForecasts });

        expect(minPointsOptions().map((option) => option.label))
            .toEqual(['100', '110', '120', '130', '140', '150', '160', '170', '180', '190', '200+']);
        expect(minPointsOptions().at(-1)?.value).toBe(200);
        expect(fixture.componentInstance.minPoints()).toBe(160);
        expect(fixture.nativeElement.querySelector('p-select')?.textContent).toContain('160');
    });

    it('asks the first page again with the new minimum when another minimum is chosen', async () => {
        const getNextRoundForecasts = jasmine.createSpy('getNextRoundForecasts').and.returnValue(of(page));
        const fixture = await render({ getNextRoundForecasts });
        fixture.componentInstance.loadPage({ first: 10, rows: 5 });

        fixture.componentInstance.changeMinPoints(200);
        fixture.detectChanges();

        expect(getNextRoundForecasts).toHaveBeenCalledWith(0, 5, 200);
        expect(fixture.componentInstance.first()).toBe(0);
        expect(fixture.componentInstance.minPoints()).toBe(200);
    });
});
