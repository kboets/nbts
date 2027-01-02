import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { By } from '@angular/platform-browser';
import { of, throwError } from 'rxjs';
import { ConfigurationComponent } from './configuration.component';
import { AlgorithmFormComponent } from './algorithm-form.component';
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

    it('shows the points of the algorithm per rule, without a field to change them', async () => {
        const fixture = await create({ getAlgorithm: () => of(INITIAL) });
        const element: HTMLElement = fixture.nativeElement;

        expect(rules(element)).toEqual({
            Thuiswedstrijden: ['Gewonnen +20', 'Gelijk +5', 'Verloren -10'],
            Uitwedstrijden: ['Gewonnen +30', 'Gelijk 0', 'Verloren -5'],
            Booster: ['Recentste wedstrijd ± 20', 'Wedstrijd daarvoor ± 10'],
            'Volgende wedstrijd': ['Thuis +10', 'Uit -10']
        });
        expect(element.textContent).toContain('Alleen-lezen');
        expect(element.querySelector('input, textarea, p-select')).toBeNull();
    });

    const deleteButton = (element: HTMLElement) => Array.from(element.querySelectorAll('button')).find((button) => button.textContent!.includes('Verwijderen'))!;
    /** the buttons of the confirmation, which may be shown outside the page */
    const confirmButton = (label: string) => Array.from(document.querySelectorAll<HTMLButtonElement>('[role="alertdialog"] button')).find((button) => button.textContent!.includes(label))!;

    it('cannot delete the only algorithm and says why', async () => {
        const fixture = await create({ getAlgorithm: () => of(INITIAL) });

        expect(deleteButton(fixture.nativeElement).disabled).toBeTrue();
        expect(fixture.nativeElement.textContent).toContain('Dit is het enige algoritme');
    });

    it('deletes the chosen algorithm after a confirmation and shows one that is left', async () => {
        let names = ['form', 'initial'];
        const deleteAlgorithm = jasmine.createSpy('deleteAlgorithm').and.callFake((name: string) => {
            names = names.filter((other) => other !== name);
            return of(undefined);
        });
        const fixture = await create({ getAlgorithms: () => of(names), getAlgorithm: (name: string) => of({ ...INITIAL, name }), deleteAlgorithm });

        deleteButton(fixture.nativeElement).click();
        await fixture.whenStable();
        expect(Array.from(document.querySelectorAll('[role="alertdialog"]')).map((dialog) => dialog.textContent).join()).toContain('Moet het algoritme "initial" verwijderd worden?');
        expect(deleteAlgorithm).not.toHaveBeenCalled();

        confirmButton('Verwijderen').click();
        await fixture.whenStable();

        expect(deleteAlgorithm).toHaveBeenCalledOnceWith('initial');
        expect(fixture.componentInstance.algorithm()).toBe('form');
        expect(fixture.nativeElement.querySelector('[data-testid="algorithm"]').textContent).toBe('form');
        expect(deleteButton(fixture.nativeElement).disabled).toBeTrue();
    });

    it('opens an empty form and shows the algorithm that is added', async () => {
        let names = ['initial'];
        const fixture = await create({
            getAlgorithms: () => of(names),
            getAlgorithm: (name: string) => of({ ...INITIAL, name }),
            addAlgorithm: (algorithm: ForecastAlgorithm) => {
                names = ['form', 'initial'];
                return of(algorithm);
            }
        });
        (Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button')).find((button) => button.textContent!.includes('Nieuw algoritme')) as HTMLButtonElement).click();
        await fixture.whenStable();
        const form = fixture.debugElement.query(By.directive(AlgorithmFormComponent)).componentInstance as AlgorithmFormComponent;
        form.form.setValue({ ...INITIAL, name: 'form' });
        form.save();
        await fixture.whenStable();

        expect(fixture.componentInstance.adding()).toBeFalse();
        expect(fixture.componentInstance.algorithm()).toBe('form');
        expect(fixture.nativeElement.querySelector('app-forecast-algorithm p-select').textContent).toContain('form');
        expect(deleteButton(fixture.nativeElement).disabled).toBeFalse();
    });

    it('deletes nothing when the confirmation is cancelled', async () => {
        const deleteAlgorithm = jasmine.createSpy('deleteAlgorithm');
        const fixture = await create({ getAlgorithms: () => of(['form', 'initial']), getAlgorithm: () => of(INITIAL), deleteAlgorithm });

        deleteButton(fixture.nativeElement).click();
        await fixture.whenStable();
        confirmButton('Annuleren').click();
        await fixture.whenStable();

        expect(deleteAlgorithm).not.toHaveBeenCalled();
    });

    it('says so when the algorithm cannot be deleted', async () => {
        const fixture = await create({
            getAlgorithms: () => of(['form', 'initial']),
            getAlgorithm: () => of(INITIAL),
            deleteAlgorithm: () => throwError(() => new HttpErrorResponse({ status: 500 }))
        });

        deleteButton(fixture.nativeElement).click();
        await fixture.whenStable();
        confirmButton('Verwijderen').click();
        await fixture.whenStable();

        expect(fixture.nativeElement.textContent).toContain('kon niet verwijderd worden (fout 500)');
        expect(fixture.componentInstance.algorithm()).toBe('initial');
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
