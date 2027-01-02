import { Component, inject, input, output, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { AbstractControl, FormControl, FormGroup, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { InputNumberModule } from 'primeng/inputnumber';
import { InputTextModule } from 'primeng/inputtext';
import { ForecastService } from '../../service/forecast.service';
import { ForecastAlgorithm } from '../../shared/models/forecastAlgorithm';

/** the same limits as the API */
const MAX_POINTS = 1000;
const NAME_PATTERN = /^\s*[\p{L}\p{N}][\p{L}\p{N} _-]*$/u;

const points = (min = -MAX_POINTS) => new FormControl<number | null>(null, [Validators.required, Validators.min(min), Validators.max(MAX_POINTS)]);

/**
 * An empty form for a new algorithm: its name and all its points.
 */
@Component({
    selector: 'app-algorithm-form',
    standalone: true,
    imports: [ReactiveFormsModule, ButtonModule, InputNumberModule, InputTextModule],
    templateUrl: './algorithm-form.component.html'
})
export class AlgorithmFormComponent {
    private forecastService = inject(ForecastService);

    /** the names that are taken */
    readonly names = input<string[]>([]);
    readonly added = output<ForecastAlgorithm>();
    readonly cancelled = output<void>();

    readonly saving = signal(false);
    readonly error = signal<string | undefined>(undefined);

    protected readonly maxPoints = MAX_POINTS;
    protected readonly groups = [
        { key: 'homeMatch', title: 'Thuiswedstrijden', explanation: 'Voor elk van de laatste 3 thuiswedstrijden.', min: -MAX_POINTS, fields: matchFields() },
        { key: 'awayMatch', title: 'Uitwedstrijden', explanation: 'Voor elk van de laatste 3 uitwedstrijden.', min: -MAX_POINTS, fields: matchFields() },
        {
            key: 'booster',
            title: 'Booster',
            explanation: 'Erbij bij winst, eraf bij verlies. Vul een positief getal of 0 in.',
            min: 0,
            fields: [
                { key: 'firstMatch', label: 'Recentste wedstrijd' },
                { key: 'secondMatch', label: 'Wedstrijd daarvoor' }
            ]
        },
        {
            key: 'nextMatch',
            title: 'Volgende wedstrijd',
            explanation: 'Voor de wedstrijd die voorspeld wordt.',
            min: -MAX_POINTS,
            fields: [
                { key: 'home', label: 'Thuis' },
                { key: 'away', label: 'Uit' }
            ]
        }
    ];

    readonly form = new FormGroup({
        name: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(40), Validators.pattern(NAME_PATTERN), (control) => this.nameTaken(control)] }),
        homeMatch: new FormGroup({ win: points(), draw: points(), loss: points() }),
        awayMatch: new FormGroup({ win: points(), draw: points(), loss: points() }),
        booster: new FormGroup({ firstMatch: points(0), secondMatch: points(0) }),
        nextMatch: new FormGroup({ home: points(), away: points() })
    });

    protected invalid(path: string): boolean {
        const control = this.form.get(path)!;
        return control.invalid && control.touched;
    }

    protected nameError(): string {
        const errors = this.form.controls.name.errors ?? {};
        if (errors['taken']) {
            return 'Er bestaat al een algoritme met deze naam.';
        }
        return errors['required'] ? 'Vul een naam in.' : 'Gebruik maximaal 40 letters, cijfers, spaties, - of _, en begin met een letter of cijfer.';
    }

    save() {
        this.error.set(undefined);
        if (this.form.invalid) {
            this.form.markAllAsTouched();
            this.error.set('Vul de naam en alle punten correct in.');
            return;
        }
        this.saving.set(true);
        // a valid form has no empty points
        const algorithm = this.form.getRawValue() as ForecastAlgorithm;
        this.forecastService.addAlgorithm({ ...algorithm, name: algorithm.name.trim() }).subscribe({
            next: (added) => this.added.emit(added),
            error: (error: HttpErrorResponse) => {
                this.saving.set(false);
                this.error.set(error.status === 409 ? 'Er bestaat al een algoritme met deze naam.' : `Het algoritme kon niet opgeslagen worden (fout ${error.status}).`);
            }
        });
    }

    private nameTaken(control: AbstractControl<string>): ValidationErrors | null {
        const name = control.value.trim().toLowerCase();
        return this.names().some((other) => other.toLowerCase() === name) ? { taken: true } : null;
    }
}

function matchFields() {
    return [
        { key: 'win', label: 'Gewonnen' },
        { key: 'draw', label: 'Gelijk' },
        { key: 'loss', label: 'Verloren' }
    ];
}
