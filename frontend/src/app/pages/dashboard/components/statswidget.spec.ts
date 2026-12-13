import { provideZonelessChangeDetection, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { StatsWidget } from './statswidget';
import { AdminService } from '../../service/admin.service';
import { NextForecastsStore } from '../../service/next-forecasts.store';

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
