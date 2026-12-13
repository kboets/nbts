import {provideZonelessChangeDetection, signal} from '@angular/core';
import {TestBed} from '@angular/core/testing';
import {of, throwError} from 'rxjs';
import {HttpErrorResponse} from '@angular/common/http';
import {ForecastsComponent} from './forecasts.component';
import {ForecastService} from '../../service/forecast.service';
import {LeagueService} from '../../service/league.service';

describe('ForecastsComponent calculation dialog', () => {
    it('opens and closes the selected score calculation', async () => {
        const league = {
            leagueId: 1, season: '2026', name: 'League', countryCode: 'BE',
            logo: '', start: new Date(), end: new Date(), current: true
        };
        const forecast = {
            leagueName: 'League', countryCode: 'BE', round: 2,
            forecastDetails: [
                {team: 'Team A', opponent: 'Team B', nextMatchHomeTeam: 'Team A',
                    nextMatchDate: '2026-01-01', totalOwnPoints: 62, totalOpponentPoints: 20,
                    totalPoints: 42, calculationHtml: '<p>Calculation A</p>'},
                {team: 'Team B', opponent: 'Team A', nextMatchHomeTeam: 'Team A',
                    nextMatchDate: '2026-01-01', totalOwnPoints: 20, totalOpponentPoints: 0,
                    totalPoints: 20, calculationHtml: '<p>Calculation B</p>'},
                {team: 'Team C', opponent: 'Team D', nextMatchHomeTeam: 'Team C',
                    nextMatchDate: '2026-01-01', totalPoints: 10},
                {team: 'Team D', opponent: 'Team C', nextMatchHomeTeam: 'Team C',
                    nextMatchDate: '2026-01-01', totalOwnPoints: 1, totalOpponentPoints: -5, totalPoints: 6}
            ]
        };
        await TestBed.configureTestingModule({
            imports: [ForecastsComponent],
            providers: [
                provideZonelessChangeDetection(),
                {provide: LeagueService, useValue: {getCurrentLeagues: () => of([league])}},
                {provide: ForecastService, useValue: {
                    forecasts: signal([]), forecastsError: signal(undefined),
                    getCurrentRound: () => of(1), getForecasts: () => of([forecast]),
                    selectLeagueForForecast: () => {}, selectRoundForForecast: () => {},
                    selectSeasonForForecast: () => {}
                }}
            ]
        }).compileComponents();
        const fixture = TestBed.createComponent(ForecastsComponent);
        fixture.detectChanges();
        await fixture.whenStable();
        fixture.detectChanges();
        // leagues start collapsed: open them to see the forecasts
        fixture.componentInstance.toggleAllForecasts();
        fixture.detectChanges();
        await fixture.whenStable();

        const buttons = fixture.nativeElement.querySelectorAll('button[aria-label^="Toon scoreberekening"]') as NodeListOf<HTMLButtonElement>;
        expect(buttons.length).toBe(2);
        expect(buttons[0].closest('td')?.textContent).toContain('42');
        expect(buttons[1].closest('td')?.textContent).toContain('20');
        expect(buttons[0].closest('td')?.querySelector('div')?.textContent?.trim()).toBe('(62 - 20)');
        expect(buttons[1].closest('td')?.querySelector('div')?.textContent?.trim()).toBe('(20 - 0)');
        const teamCRow = Array.from(fixture.nativeElement.querySelectorAll('tr') as NodeListOf<HTMLTableRowElement>)
            .find(row => row.textContent?.includes('Team C'));
        expect(teamCRow?.lastElementChild?.textContent?.trim()).toBe('10');
        const teamDRow = Array.from(fixture.nativeElement.querySelectorAll('tr') as NodeListOf<HTMLTableRowElement>)
            .find(row => row.textContent?.includes('Team D') && row.cells[1]?.textContent?.trim() === 'Team D');
        expect(teamDRow?.lastElementChild?.textContent).toContain('6');
        expect(teamDRow?.lastElementChild?.querySelector('div')?.textContent?.trim()).toBe('(1 + 5)');
        expect(fixture.nativeElement.textContent).not.toContain('Calculation A');

        buttons[0].click();
        await fixture.whenStable();
        expect(document.querySelector('.forecast-calculation')?.textContent).toContain('Calculation A');
        expect(document.querySelectorAll('.forecast-calculation').length).toBe(1);
        const dialog = document.querySelector('[role="dialog"]') as HTMLElement;
        expect(dialog.textContent).toContain('Scoreberekening Team A');
        const close = dialog.querySelector('button[aria-label="Sluiten"]') as HTMLButtonElement;
        expect(close).not.toBeNull();
        close.click();
        await fixture.whenStable();
        expect(fixture.componentInstance.calculationVisible).toBeFalse();

        buttons[1].click();
        await fixture.whenStable();
        expect(document.querySelector('.forecast-calculation')?.textContent).toContain('Calculation B');
        expect(document.querySelector('[role="dialog"]')?.textContent).toContain('Scoreberekening Team B');
        expect(fixture.componentInstance.calculationVisible).toBeTrue();
        fixture.destroy();
    });
});

describe('ForecastsComponent without forecasts', () => {
    const league = (leagueId: number, name: string) => ({
        leagueId, season: '2026', name, countryCode: 'BE',
        logo: '', start: new Date(), end: new Date(), current: true
    });

    /** Renders the page with all leagues expanded, so their messages are shown. */
    async function render(leagues: object[], forecastService: object) {
        const fixture = await renderCollapsed(leagues, forecastService);
        fixture.componentInstance.toggleAllForecasts();
        fixture.detectChanges();
        await fixture.whenStable();
        return fixture;
    }

    async function renderCollapsed(leagues: object[], forecastService: object) {
        await TestBed.configureTestingModule({
            imports: [ForecastsComponent],
            providers: [
                provideZonelessChangeDetection(),
                {provide: LeagueService, useValue: {getCurrentLeagues: () => of(leagues)}},
                {provide: ForecastService, useValue: {
                    forecasts: signal([]), forecastsError: signal(undefined),
                    selectLeagueForForecast: () => {}, selectRoundForForecast: () => {},
                    selectSeasonForForecast: () => {}, ...forecastService
                }}
            ]
        }).compileComponents();
        const fixture = TestBed.createComponent(ForecastsComponent);
        fixture.detectChanges();
        await fixture.whenStable();
        fixture.detectChanges();
        return fixture;
    }

    it('opens with only the leagues, and expands and collapses them with the button', async () => {
        const forecast = {leagueName: 'League', countryCode: 'BE', round: 2, forecastDetails: [
            {team: 'Team A', opponent: 'Team B', nextMatchHomeTeam: 'Team A', nextMatchDate: '2026-01-01', totalPoints: 42}
        ]};
        const fixture = await renderCollapsed([league(1, 'League')], {
            getCurrentRound: () => of(2), getForecasts: () => of([forecast])
        });
        const button = () => fixture.nativeElement.querySelector('p-button button') as HTMLButtonElement;

        expect(fixture.nativeElement.textContent).toContain('League');
        expect(fixture.nativeElement.textContent).not.toContain('Team A');
        expect(button().textContent).toContain('Alles uitklappen');

        button().click();
        fixture.detectChanges();
        await fixture.whenStable();
        expect(fixture.nativeElement.textContent).toContain('Team A');
        expect(button().textContent).toContain('Alles inklappen');

        button().click();
        fixture.detectChanges();
        await fixture.whenStable();
        expect(fixture.nativeElement.textContent).not.toContain('Team A');
        expect(button().textContent).toContain('Alles uitklappen');
        fixture.destroy();
    });

    it('keeps a league whose forecast is not calculated yet and says so', async () => {
        const fixture = await render([league(1, 'League')], {
            getCurrentRound: () => of(7), getForecasts: () => of([])
        });

        const text = fixture.nativeElement.textContent as string;
        expect(text).toContain('League');
        expect(text).toContain('Ronde 7');
        expect(text).toContain('Nog geen voorspellingen beschikbaar voor ronde 7.');
        expect(text).toContain('Alles inklappen');
        fixture.destroy();
    });

    it('says the current round is not known yet when the API has no current round', async () => {
        const fixture = await render([league(1, 'New League')], {
            getCurrentRound: () => throwError(() => new HttpErrorResponse({status: 404, statusText: 'Not Found'})),
            getForecasts: () => of([])
        });

        const text = fixture.nativeElement.textContent as string;
        expect(text).toContain('New League');
        expect(text).toContain('Nog geen voorspellingen beschikbaar: de huidige ronde is nog niet gekend.');
        expect(text).not.toContain('Http failure');
        fixture.destroy();
    });

    it('shows a readable error for other failures, next to leagues that do have forecasts', async () => {
        const forecast = {leagueName: 'League', countryCode: 'BE', round: 2, forecastDetails: [
            {team: 'Team A', opponent: 'Team B', nextMatchHomeTeam: 'Team A', nextMatchDate: '2026-01-01', totalPoints: 42}
        ]};
        const fixture = await render([league(1, 'League'), league(2, 'Broken League')], {
            getCurrentRound: (leagueId: number) => of(2),
            getForecasts: (leagueId: number) => leagueId === 1
                ? of([forecast])
                : throwError(() => new HttpErrorResponse({status: 500, statusText: 'Server Error'}))
        });

        const text = fixture.nativeElement.textContent as string;
        expect(text).toContain('Team A');
        expect(text).toContain('Broken League');
        expect(text).toContain('Voorspellingen konden niet geladen worden (fout 500)');
        fixture.destroy();
    });

    it('says there are no competitions selected', async () => {
        const fixture = await render([], {getCurrentRound: () => of(1), getForecasts: () => of([])});

        expect(fixture.nativeElement.textContent).toContain('Er zijn nog geen competities geselecteerd');
        fixture.destroy();
    });
});
