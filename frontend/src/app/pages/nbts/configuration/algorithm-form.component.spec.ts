import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { AlgorithmFormComponent } from './algorithm-form.component';
import { ForecastService } from '../../service/forecast.service';
import { ForecastAlgorithm } from '../../shared/models/forecastAlgorithm';

const FORM: ForecastAlgorithm = {
    name: 'form',
    homeMatch: { win: 20, draw: 0, loss: -10 },
    awayMatch: { win: 30, draw: 10, loss: -5 },
    booster: { firstMatch: 20, secondMatch: 0 },
    nextMatch: { home: 10, away: -10 }
};

describe('AlgorithmFormComponent', () => {
    async function create(response = of(FORM)) {
        const addAlgorithm = jasmine.createSpy('addAlgorithm').and.returnValue(response);
        await TestBed.configureTestingModule({
            imports: [AlgorithmFormComponent],
            providers: [provideZonelessChangeDetection(), { provide: ForecastService, useValue: { addAlgorithm } }]
        }).compileComponents();
        const fixture = TestBed.createComponent(AlgorithmFormComponent);
        fixture.componentRef.setInput('names', ['initial']);
        const added = jasmine.createSpy('added');
        fixture.componentInstance.added.subscribe(added);
        await fixture.whenStable();
        const element: HTMLElement = fixture.nativeElement;
        const save = async () => {
            (element.querySelector('button[type="submit"]') as HTMLButtonElement).click();
            await fixture.whenStable();
        };
        return { fixture, element, addAlgorithm, added, save, form: fixture.componentInstance.form };
    }

    it('starts empty, with a field for the name and for all points', async () => {
        const { element } = await create();

        const inputs = Array.from(element.querySelectorAll('input'));
        expect(inputs.length).toBe(11);
        expect(inputs.every((field) => field.value === '')).toBeTrue();
        // every field has a label
        expect(inputs.every((field) => element.querySelector(`label[for="${field.id}"]`) !== null)).toBeTrue();
    });

    it('saves a complete algorithm, with zero and negative points', async () => {
        const { addAlgorithm, added, save, form } = await create();
        form.setValue({ ...FORM, name: ' form ' });

        await save();

        expect(addAlgorithm).toHaveBeenCalledOnceWith(FORM);
        expect(added).toHaveBeenCalledOnceWith(FORM);
    });

    it('saves nothing while something is missing', async () => {
        const { element, addAlgorithm, save, form } = await create();
        form.setValue({ ...FORM, homeMatch: { win: 20, draw: null, loss: -10 } });

        await save();

        expect(addAlgorithm).not.toHaveBeenCalled();
        expect(element.textContent).toContain('Vul de naam en alle punten correct in.');
        expect(Array.from(element.querySelectorAll('small')).map((message) => message.textContent)).toEqual(['Vul een getal in.']);
    });

    it('refuses names that exist or that the API does not allow, and negative booster points', async () => {
        const { form } = await create();
        const nameIsValid = (name: string) => {
            form.controls.name.setValue(name);
            return form.controls.name.valid;
        };

        expect(['form', 'Vorm 2_a-b', 'élan'].map(nameIsValid)).toEqual([true, true, true]);
        expect(['', '  ', 'initial', ' Initial', 'a/b', '-form', 'a'.repeat(41)].map(nameIsValid)).toEqual(Array(7).fill(false));
        form.controls.booster.controls.firstMatch.setValue(-1);
        expect(form.controls.booster.valid).toBeFalse();
    });

    it('keeps the form and says why when the algorithm cannot be saved', async () => {
        const { element, added, save, form } = await create(throwError(() => new HttpErrorResponse({ status: 409 })));
        form.setValue(FORM);

        await save();

        expect(added).not.toHaveBeenCalled();
        expect(element.textContent).toContain('Er bestaat al een algoritme met deze naam.');
        expect(form.getRawValue()).toEqual(FORM);
    });
});
