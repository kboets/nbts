import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { By } from '@angular/platform-browser';
import { of, throwError } from 'rxjs';
import { ConfigurationComponent } from './configuration.component';
import { ForecastService } from '../../service/forecast.service';
import { ForecastAlgorithmComponent } from '../../shared/forecast-algorithm.component';
import { ForecastAlgorithm } from '../../shared/models/forecastAlgorithm';

const INITIAL: ForecastAlgorithm = {
    name: 'initial',
    homeMatch: { win: 20, draw: 5, loss: -10 },
    awayMatch: { win: 30, draw: 0, loss: -5 },
    nextMatch: { home: 10, away: -10 },
    booster: { firstMatch: 20, secondMatch: 10 }
};

describe('ConfigurationComponent', () => {
    async function create(forecastService: object) {
        await TestBed.configureTestingModule({
            imports: [ConfigurationComponent],
            providers: [provideZonelessChangeDetection(), { provide: ForecastService, useValue: { getAlgorithms: () => of(['initial']), ...forecastService } }]
        }).compileComponents();
        const fixture = TestBed.createComponent(ConfigurationComponent);
        await fixture.whenStable();
        return fixture;
    }

    /** the title of every rule, with its points */
    function rules(element: HTMLElement): Record<string, string[]> {
        return Object.fromEntries(
            Array.from(element.querySelectorAll('[data-testid="rule"]')).map((rule) => [
                rule.querySelector('h2')!.textContent!,
                Array.from(rule.querySelectorAll('[data-testid="points"]')).map((row) => `${row.querySelector('dt')!.textContent} ${row.querySelector('dd')!.textContent}`)
            ])
        );
    }

    it('shows the points of the algorithm per rule, without anything to change them', async () => {
        const fixture = await create({ getAlgorithm: () => of(INITIAL) });
        const element: HTMLElement = fixture.nativeElement;

        expect(rules(element)).toEqual({
            Thuiswedstrijden: ['Gewonnen +20', 'Gelijk +5', 'Verloren -10'],
            Uitwedstrijden: ['Gewonnen +30', 'Gelijk 0', 'Verloren -5'],
            Booster: ['Recentste wedstrijd ± 20', 'Wedstrijd daarvoor ± 10'],
            'Volgende wedstrijd': ['Thuis +10', 'Uit -10']
        });
        expect(element.textContent).toContain('Alleen-lezen');
        expect(element.querySelector('input, button, textarea, p-select')).toBeNull();
    });

    it('shows another algorithm when it is chosen', async () => {
        const fixture = await create({
            getAlgorithms: () => of(['form', 'initial']),
            getAlgorithm: (name: string) => of(name === 'form' ? { ...INITIAL, name, nextMatch: { home: 25, away: 0 } } : INITIAL)
        });

        (fixture.debugElement.query(By.directive(ForecastAlgorithmComponent)).componentInstance as ForecastAlgorithmComponent).algorithm.set('form');
        await fixture.whenStable();

        expect(rules(fixture.nativeElement)['Volgende wedstrijd']).toEqual(['Thuis +25', 'Uit 0']);
    });

    it('shows an error when the algorithm cannot be loaded', async () => {
        const fixture = await create({ getAlgorithm: () => throwError(() => new HttpErrorResponse({ status: 500, statusText: 'Server Error' })) });

        expect(fixture.nativeElement.textContent).toContain('Server returned code: 500');
    });
});
