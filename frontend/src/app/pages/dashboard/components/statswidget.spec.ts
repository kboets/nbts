import { provideZonelessChangeDetection, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { leaguesLeft, StatsWidget } from './statswidget';
import { LeagueStore } from '../../service/league.store';
import type { League } from '../../shared/models/league';
import { AdminService } from '../../service/admin.service';
import { NextForecastsStore } from '../../service/next-forecasts.store';

describe('leaguesLeft', () => {
    it('counts the leagues that still fit in the daily API budget at 3 calls per league', () => {
        expect(leaguesLeft(0)).toBe(33);
        expect(leaguesLeft(8)).toBe(25);
        expect(leaguesLeft(32)).toBe(1);
        expect(leaguesLeft(33)).toBe(0);
        expect(leaguesLeft(40)).toBe(0);
    });
});

describe('StatsWidget selected competitions', () => {
    it('shows the selected leagues and how many can still be selected', async () => {
        await TestBed.configureTestingModule({
            imports: [StatsWidget],
            providers: [
                provideZonelessChangeDetection(),
                { provide: AdminService, useValue: { apiCounter: signal(17), apiCounterError: signal(undefined), refreshApiCounter: () => {} } }
            ]
        }).compileComponents();
        const leagueStore = TestBed.inject(LeagueStore);
        leagueStore.setLeagues(Array.from({ length: 8 }, (_, i) => ({ leagueId: i }) as unknown as League));
        const fixture = TestBed.createComponent(StatsWidget);
        fixture.detectChanges();
        await fixture.whenStable();

        const card = Array.from(fixture.nativeElement.querySelectorAll('.card') as NodeListOf<HTMLElement>)
            .find((c) => c.textContent?.includes('Geselecteerde competities'));
        expect(card?.querySelector('.text-xl')?.textContent?.trim()).toBe('8');
        expect(card?.textContent?.replace(/\s+/g, ' ')).toContain('25 nog te selecteren');
        expect(card?.querySelector('.text-green-500')?.textContent?.trim()).toBe('25');
        expect(card?.querySelector('[title]')?.getAttribute('title')).toContain('3 API-calls per dag');

        leagueStore.setLeagues(Array.from({ length: 33 }, (_, i) => ({ leagueId: i }) as unknown as League));
        fixture.detectChanges();
        expect(card?.querySelector('.text-red-500')?.textContent?.trim()).toBe('0');
    });
});

describe('StatsWidget number of forecasts', () => {
    async function render() {
        await TestBed.configureTestingModule({
            imports: [StatsWidget],
            providers: [
                provideZonelessChangeDetection(),
                { provide: AdminService, useValue: { apiCounter: signal(17), apiCounterError: signal(undefined), refreshApiCounter: () => {} } }
            ]
        }).compileComponents();
        const fixture = TestBed.createComponent(StatsWidget);
        fixture.detectChanges();
        await fixture.whenStable();
        return fixture;
    }

    function forecastsCard(fixture: { nativeElement: HTMLElement }): HTMLElement | undefined {
        return Array.from(fixture.nativeElement.querySelectorAll('.card') as NodeListOf<HTMLElement>)
            .find((card) => card.textContent?.includes('Aantal voorspellingen'));
    }

    it('shows the number of forecasts that reach the chosen minimum points', async () => {
        const fixture = await render();
        const store = TestBed.inject(NextForecastsStore);

        store.minPoints.set(170);
        store.setTotal(9);
        fixture.detectChanges();

        const card = forecastsCard(fixture);
        expect(card).toBeDefined();
        expect(card?.textContent).not.toContain('Customers');
        expect(card?.querySelector('.text-xl')?.textContent?.trim()).toBe('9');
        expect(card?.textContent?.replace(/\s+/g, ' ')).toContain('170+ punten, komende wedstrijden');
    });

    it('shows loading until the forecasts widget reported a total, and the error when it failed', async () => {
        const fixture = await render();
        const store = TestBed.inject(NextForecastsStore);

        expect(forecastsCard(fixture)?.textContent).toContain('Loading…');

        store.setError('Server returned code: 500');
        fixture.detectChanges();

        expect(forecastsCard(fixture)?.textContent).toContain('Server returned code: 500');
    });
});
