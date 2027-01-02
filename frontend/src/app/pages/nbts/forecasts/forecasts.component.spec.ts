import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { By } from '@angular/platform-browser';
import { of, Subject, throwError } from 'rxjs';
import { ForecastsComponent } from './forecasts.component';
import { ForecastAlgorithmComponent } from '../../shared/forecast-algorithm.component';
import { ForecastAllLeaguesComponent } from './forecast-all-leagues.component';
import { ForecastLeagueComponent } from './forecast-league.component';
import { ForecastThresholdComponent } from './forecast-threshold.component';
import { breakdown } from './forecast-table.component';
import { ForecastService } from '../../service/forecast.service';
import { LeagueService } from '../../service/league.service';
import { ForecastDetail } from '../../shared/models/forecastDetail';

describe('ForecastsComponent', () => {
    const league = (leagueId: number, name: string) => ({
        leagueId, season: '2026', name, countryCode: 'BE', logo: '', start: new Date(), end: new Date(), current: true
    });
    const detail = (team: string, totalPoints: number, extra: Partial<ForecastDetail> = {}): ForecastDetail => ({
        team, opponent: 'Opponent', nextMatchHomeTeam: team, nextMatchDate: '2026-01-02', totalPoints, ...extra
    });
    const forecast = (details: ForecastDetail[]) => ({ leagueName: 'League', countryCode: 'BE', round: 7, forecastDetails: details });

    async function render(leagues: object[], forecastService: object) {
        await TestBed.configureTestingModule({
            imports: [ForecastsComponent],
            providers: [
                provideZonelessChangeDetection(),
                { provide: LeagueService, useValue: { getCurrentLeagues: () => of(leagues) } },
                { provide: ForecastService, useValue: { getAlgorithms: () => of(['initial']), getCurrentRound: () => of(7), getForecasts: () => of([]), ...forecastService } }
            ]
        }).compileComponents();
        const fixture = TestBed.createComponent(ForecastsComponent);
        await fixture.whenStable();
        return fixture;
    }

    const element = (fixture: ComponentFixture<ForecastsComponent>, type: any) => fixture.debugElement.query(By.directive(type)).nativeElement as HTMLElement;
    const allTab = (fixture: ComponentFixture<ForecastsComponent>) => element(fixture, ForecastAllLeaguesComponent);
    const leagueTab = (fixture: ComponentFixture<ForecastsComponent>) => element(fixture, ForecastLeagueComponent);
    const thresholdButton = (parent: Element) => parent.querySelector('app-forecast-threshold p-button button') as HTMLButtonElement;
    const rows = (parent: Element) =>
        Array.from(parent.querySelectorAll('tbody tr')).map((row) => Array.from(row.querySelectorAll('td')).map((cell) => cell.textContent!.replace(/\s+/g, ' ').trim()));

    afterEach(() => TestBed.resetTestingModule());

    it('shows a table per league with all its forecasts when asked for all, highest points first', async () => {
        const getForecasts = jasmine.createSpy('getForecasts').and.callFake((leagueId: number) =>
            of([forecast(leagueId === 1
                ? [detail('Low', -20), detail('High', 170, { nextMatchHomeTeam: 'Opponent', totalOwnPoints: 190, totalOpponentPoints: 20 })]
                : [detail('Ajax', 90)])])
        );
        const fixture = await render([league(1, 'Jupiler Pro League'), league(2, 'Eredivisie')], { getForecasts });

        const tabs = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('[role="tab"]')).map((tab) => tab.textContent!.trim());
        expect(tabs).toEqual(['Alle competities', 'Per competitie']);
        thresholdButton(allTab(fixture)).click();
        await fixture.whenStable();
        const sections = allTab(fixture).querySelectorAll('[data-testid="league"]');
        expect(sections.length).toBe(2);
        // ordered by name
        expect(sections[0].textContent).toContain('Eredivisie');
        expect(sections[1].textContent!.replace(/\s+/g, ' ')).toContain('Jupiler Pro League (BE) · ronde 7 · seizoen 2026');
        expect(rows(sections[1])).toEqual([
            ['02/01/2026', 'Opponent - High', '190 - 20', '170'],
            ['02/01/2026', 'Low - Opponent', '', '-20']
        ]);
        expect(sections[1].querySelector('tbody .font-bold')!.textContent).toBe('High');
        // both tabs share the loaded forecasts
        expect(getForecasts).toHaveBeenCalledTimes(2);
        expect(getForecasts).toHaveBeenCalledWith(1, 7, 2026, 'initial');
    });

    it('shows one league from 160 points, and from another threshold or for another league when chosen', async () => {
        const fixture = await render([league(1, 'A League'), league(2, 'B League')], {
            getForecasts: (leagueId: number) => of([forecast(leagueId === 1 ? [detail('A200', 200), detail('A160', 160), detail('A159', 159)] : [detail('B100', 100)])])
        });
        const component = fixture.debugElement.query(By.directive(ForecastLeagueComponent)).componentInstance as ForecastLeagueComponent;
        const teams = () => rows(leagueTab(fixture)).map((cells) => cells[1]);

        expect(teams()).toEqual(['A200 - Opponent', 'A160 - Opponent']);
        expect(leagueTab(fixture).querySelector('[data-testid="league-totals"]')!.textContent).toBe('Ronde 7 · 2 van 3 voorspellingen');

        component.threshold.set(200);
        await fixture.whenStable();
        expect(teams()).toEqual(['A200 - Opponent']);

        component.selectedLeagueId.set(2);
        await fixture.whenStable();
        expect(leagueTab(fixture).textContent).toContain('Geen voorspellingen met minstens 200 punten voor deze ronde.');

        component.threshold.set(100);
        await fixture.whenStable();
        expect(teams()).toEqual(['B100 - Opponent']);

        thresholdButton(leagueTab(fixture)).click();
        component.selectedLeagueId.set(1);
        await fixture.whenStable();
        expect(teams()).toEqual(['A200 - Opponent', 'A160 - Opponent', 'A159 - Opponent']);
    });

    it('shows all leagues from 160 points, from another threshold, or everything and back', async () => {
        const fixture = await render([league(1, 'A League'), league(2, 'B League')], {
            getForecasts: (leagueId: number) => of([forecast(leagueId === 1 ? [detail('A200', 200), detail('A160', 160), detail('A159', 159)] : [detail('B100', 100)])])
        });
        const tab = allTab(fixture);
        const threshold = fixture.debugElement.query(By.directive(ForecastAllLeaguesComponent)).query(By.directive(ForecastThresholdComponent)).componentInstance as ForecastThresholdComponent;
        const teams = () => rows(tab).map((cells) => cells[1].replace(' - Opponent', ''));
        const totals = () => tab.querySelector('[data-testid="totals"]')!.textContent;

        expect(teams()).toEqual(['A200', 'A160']);
        expect(totals()).toBe('2 van 4 voorspellingen');
        // a league without such a forecast stays visible
        expect(tab.textContent).toContain('B League');
        expect(tab.textContent).toContain('Geen voorspellingen met minstens 160 punten voor deze ronde.');

        threshold.choose(200);
        await fixture.whenStable();
        expect(teams()).toEqual(['A200']);

        expect(thresholdButton(tab).textContent).toContain('Toon alles');
        thresholdButton(tab).click();
        await fixture.whenStable();
        expect(teams()).toEqual(['A200', 'A160', 'A159', 'B100']);
        expect(totals()).toBe('4 van 4 voorspellingen');

        // back to the last chosen threshold
        expect(thresholdButton(tab).textContent).toContain('Toon vanaf 200');
        thresholdButton(tab).click();
        await fixture.whenStable();
        expect(teams()).toEqual(['A200']);
        // the other tab keeps its own threshold
        expect(rows(leagueTab(fixture)).length).toBe(2);
    });

    it('shows the only algorithm as text', async () => {
        const fixture = await render([league(1, 'League')], {});

        const algorithm = element(fixture, ForecastAlgorithmComponent);
        expect(algorithm.querySelector('[data-testid="algorithm"]')!.textContent).toBe('initial');
        expect(algorithm.querySelector('p-select')).toBeNull();
    });

    it('shows the forecasts of the default algorithm when the algorithms cannot be loaded', async () => {
        const fixture = await render([league(1, 'League')], {
            getAlgorithms: () => throwError(() => new HttpErrorResponse({ status: 500 })),
            getForecasts: () => of([forecast([detail('Team A', 242)])])
        });

        expect(element(fixture, ForecastAlgorithmComponent).textContent).toContain('initial');
        expect(rows(allTab(fixture)).length).toBe(1);
    });

    it('chooses between several algorithms and keeps the chosen league and threshold', async () => {
        const slow = new Subject<object[]>();
        const fixture = await render([league(1, 'A League'), league(2, 'B League')], {
            getAlgorithms: () => of(['form', 'initial', 'slow']),
            getForecasts: (leagueId: number, _round: number, _season: number, algorithm: string) => (algorithm === 'slow' ? slow : of([forecast([detail(algorithm + leagueId, 120)])]))
        });
        const choice = fixture.debugElement.query(By.directive(ForecastAlgorithmComponent)).componentInstance as ForecastAlgorithmComponent;
        const leagueComponent = fixture.debugElement.query(By.directive(ForecastLeagueComponent)).componentInstance as ForecastLeagueComponent;
        const teams = () => rows(leagueTab(fixture)).map((cells) => cells[1]);
        expect(element(fixture, ForecastAlgorithmComponent).querySelector('p-select')!.textContent).toContain('initial');
        leagueComponent.selectedLeagueId.set(2);
        leagueComponent.threshold.set(100);
        await fixture.whenStable();
        expect(teams()).toEqual(['initial2 - Opponent']);

        // the forecasts of the previous algorithm are gone while the new ones load
        choice.algorithm.set('slow');
        await fixture.whenStable();
        expect(leagueTab(fixture).textContent).toContain('Voorspellingen laden...');

        choice.algorithm.set('form');
        await fixture.whenStable();
        // an answer that comes too late is ignored
        slow.next([forecast([detail('slow', 200)])]);
        await fixture.whenStable();
        expect(teams()).toEqual(['form2 - Opponent']);
    });

    it('opens and closes the score calculation of a forecast', async () => {
        const fixture = await render([league(1, 'League')], {
            getForecasts: () => of([forecast([detail('Team A', 242, { calculationHtml: '<p>Calculation A</p>' }), detail('Team B', 20)])])
        });
        // only the forecast that has a calculation gets a question mark
        const buttons = allTab(fixture).querySelectorAll<HTMLButtonElement>('button[aria-label^="Toon scoreberekening"]');
        expect(buttons.length).toBe(1);

        buttons[0].click();
        await fixture.whenStable();
        const dialog = document.querySelector('[role="dialog"]') as HTMLElement;
        expect(dialog.textContent).toContain('Scoreberekening Team A');
        expect(dialog.querySelector('.forecast-calculation')!.textContent).toBe('Calculation A');

        (dialog.querySelector('button[aria-label="Sluiten"]') as HTMLButtonElement).click();
        await fixture.whenStable();
        expect(fixture.componentInstance.calculationVisible()).toBeFalse();
    });

    it('keeps a league whose forecast is not calculated yet and says so', async () => {
        const fixture = await render([league(1, 'League')], {});

        for (const tab of [allTab(fixture), leagueTab(fixture)]) {
            expect(tab.textContent).toContain('League');
            expect(tab.textContent).toContain('Nog geen voorspellingen beschikbaar voor ronde 7.');
        }
    });

    it('says the current round is not known yet when the API has no current round', async () => {
        const fixture = await render([league(1, 'New League')], {
            getCurrentRound: () => throwError(() => new HttpErrorResponse({ status: 404, statusText: 'Not Found' }))
        });

        expect(allTab(fixture).textContent).toContain('Nog geen voorspellingen beschikbaar: de huidige ronde is nog niet gekend.');
        expect(allTab(fixture).textContent).not.toContain('Http failure');
    });

    it('shows a readable error for other failures, next to leagues that do have forecasts', async () => {
        const fixture = await render([league(1, 'League'), league(2, 'Broken League')], {
            getForecasts: (leagueId: number) =>
                leagueId === 1 ? of([forecast([detail('Team A', 242)])]) : throwError(() => new HttpErrorResponse({ status: 500, statusText: 'Server Error' }))
        });

        expect(allTab(fixture).textContent).toContain('Team A');
        expect(allTab(fixture).textContent).toContain('Voorspellingen konden niet geladen worden (fout 500)');
    });

    it('says there are no competitions selected', async () => {
        const fixture = await render([], {});

        expect(fixture.nativeElement.textContent).toContain('Er zijn nog geen competities geselecteerd');
    });

    it('shows the rank of the team and the opponent behind their names, for home and away matches', async () => {
        const ranks = { teamRank: 2, opponentRank: 15 };
        const fixture = await render([league(1, 'League')], {
            getForecasts: () => of([forecast([detail('Home', 200, ranks), detail('Away', 180, { ...ranks, nextMatchHomeTeam: 'Opponent' }), detail('Old', 170, { teamRank: null, opponentRank: null })])])
        });

        expect(rows(leagueTab(fixture)).map((cells) => cells[1])).toEqual(['Home (2) - Opponent (15)', 'Opponent (15) - Away (2)', 'Old - Opponent']);
    });

    it('shows how the total is built up', () => {
        expect(breakdown(detail('A', 42, { totalOwnPoints: 62, totalOpponentPoints: 20 }))).toBe('62 - 20');
        expect(breakdown(detail('A', 6, { totalOwnPoints: 1, totalOpponentPoints: -5 }))).toBe('1 + 5');
        expect(breakdown(detail('A', 20, { totalOwnPoints: 20, totalOpponentPoints: 0 }))).toBe('20 - 0');
        expect(breakdown(detail('A', 10))).toBe('');
    });
});
