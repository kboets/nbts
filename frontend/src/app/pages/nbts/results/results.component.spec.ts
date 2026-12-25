import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import nbtsRoutes from '../nbts.routes';

describe('ResultsComponent', () => {
    const league = { leagueId: 144, name: 'Jupiler Pro League', logo: '', countryCode: 'BE', season: '2026', start: '2026-07-24', end: '2027-05-23', current: true };
    const country = { countryId: 1, countryCode: 'BE', nameNL: 'België', nameEN: 'Belgium', flagUrl: '', region: 'Europe' };
    const match = (resultId: number, round: number, isCurrent: boolean) => ({
        resultId, leagueName: 'Jupiler Pro League', homeTeam: 'Gent', awayTeam: 'Genk', homeTeamScore: 1, awayTeamScore: 0, matchDate: '2026-12-20',
        matchStatus: 'FT', homeTeamHasWon: true, homeTeamHasLost: false, round, isCurrent
    });
    const standing = { leagueId: 144, season: 2026, rank: 1, teamName: 'Gent', teamId: 1, points: 40, played: 18, won: 12, drawn: 4, lost: 2, lastUpdated: '2026-12-21' };

    let harness: RouterTestingHarness;
    let http: HttpTestingController;
    const page = () => harness.routeNativeElement as HTMLElement;
    const text = () => page().textContent!.replace(/\s+/g, ' ');

    beforeEach(async () => {
        TestBed.configureTestingModule({
            providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), provideRouter([{ path: 'nbts', children: nbtsRoutes }])]
        });
        harness = await RouterTestingHarness.create();
        http = TestBed.inject(HttpTestingController);
    });

    /** Answers the requests for countries and leagues that every page does. */
    async function answerLists() {
        await settle();
        http.match((request) => request.url.includes('/countries')).filter((request) => !request.cancelled).forEach((request) => request.flush([country]));
        http.match('/nbts/api/currentLeagues').forEach((request) => request.flush([league]));
        await settle();
    }

    async function settle() {
        await new Promise((resolve) => setTimeout(resolve));
        harness.detectChanges();
    }

    async function answerLeague() {
        http.expectOne('/nbts/api/results/144/2026').flush([match(1, 18, false), match(2, 19, true)]);
        http.expectOne('/nbts/api/standings/144/2026').flush([standing]);
        await settle();
    }

    it('opens the round and standing of the league whose glass icon is clicked in the selected competitions', async () => {
        await harness.navigateByUrl('/nbts/leagues');
        await answerLists();

        (page().querySelector('button[icon="pi pi-search"]') as HTMLButtonElement).click();
        await settle();
        await answerLists();

        expect(TestBed.inject(Router).url).toBe('/nbts/results?league=144&season=2026');
        // not the overview while the results are retrieved
        expect(text()).toContain('Resultaten laden...');
        expect(page().querySelector('p-accordion')).toBeNull();

        await answerLeague();
        expect(text()).toContain('geselecteerde speelronde (huidige) : 19');
        expect(text()).toContain('Stand');
        expect(text()).toContain('Laatst bijgewerkt: 21/12/2026');
        expect(page().querySelector('p-accordion')).toBeNull();
    });

    it('shows the overview when opened without a league, and after going back to the competitions', async () => {
        await harness.navigateByUrl('/nbts/results?league=144&season=2026');
        await answerLists();
        await answerLeague();

        const back = Array.from(page().querySelectorAll('button')).find((button) => button.textContent!.includes('Terug naar competities'))!;
        back.click();
        await settle();
        expect(TestBed.inject(Router).url).toBe('/nbts/results');
        expect(page().querySelector('p-accordion')).not.toBeNull();

        // from the menu, while a league is shown
        await harness.navigateByUrl('/nbts/results?league=144&season=2026');
        await settle();
        await answerLeague();
        expect(page().querySelector('p-accordion')).toBeNull();
        await harness.navigateByUrl('/nbts/results');
        await settle();
        expect(page().querySelector('p-accordion')).not.toBeNull();
    });

    it('says why the results of a league cannot be shown', async () => {
        await harness.navigateByUrl('/nbts/results?league=144&season=2026');
        await answerLists();
        http.expectOne('/nbts/api/results/144/2026').flush('', { status: 500, statusText: 'Server Error' });
        await settle();

        expect(page().querySelector('.text-red-500')).not.toBeNull();
        expect(text()).not.toContain('Resultaten laden...');
    });
});
