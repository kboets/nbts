import { Component, computed, inject, signal, viewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { of } from 'rxjs';
import { catchError, map, startWith, switchMap } from 'rxjs/operators';
import { ConfirmationService, MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DialogModule } from 'primeng/dialog';
import { ToastModule } from 'primeng/toast';
import { TagModule } from 'primeng/tag';
import { DEFAULT_ALGORITHM, ForecastService } from '../../service/forecast.service';
import { HttpErrorService } from '../../service/http-error.service';
import { ForecastAlgorithmComponent } from '../../shared/forecast-algorithm.component';
import { ForecastAlgorithm, MatchPoints } from '../../shared/models/forecastAlgorithm';
import { AlgorithmFormComponent } from './algorithm-form.component';

interface AlgorithmState {
    loading: boolean;
    data?: ForecastAlgorithm;
    error?: string;
}

/** The points of one calculation rule. */
interface RulePoints {
    title: string;
    explanation: string;
    rows: { label: string; points: string }[];
}

/**
 * The points of a stored algorithm, per calculation rule. The points can only be read; the algorithm can be deleted,
 * and a new one added.
 */
@Component({
    selector: 'app-configuration',
    standalone: true,
    imports: [ButtonModule, ConfirmDialogModule, DialogModule, TagModule, ToastModule, ForecastAlgorithmComponent, AlgorithmFormComponent],
    providers: [ConfirmationService, MessageService],
    templateUrl: './configuration.component.html'
})
export class ConfigurationComponent {
    private forecastService = inject(ForecastService);
    private errorService = inject(HttpErrorService);
    private confirmationService = inject(ConfirmationService);
    private messageService = inject(MessageService);

    protected readonly choice = viewChild.required(ForecastAlgorithmComponent);

    /** the name of the shown algorithm */
    readonly algorithm = signal(DEFAULT_ALGORITHM);

    private readonly state = toSignal(
        toObservable(this.algorithm).pipe(
            switchMap((name) =>
                this.forecastService.getAlgorithm(name).pipe(
                    map((data): AlgorithmState => ({ loading: false, data })),
                    catchError((error: HttpErrorResponse) => of<AlgorithmState>({ loading: false, error: this.errorService.formatError(error) })),
                    startWith<AlgorithmState>({ loading: true })
                )
            )
        ),
        { initialValue: { loading: true } as AlgorithmState }
    );

    readonly loading = computed(() => this.state().loading);
    readonly error = computed(() => this.state().error);
    readonly rules = computed<RulePoints[]>(() => {
        const algorithm = this.state().data;
        return algorithm === undefined ? [] : rulesOf(algorithm);
    });

    /** the form for a new algorithm is open */
    readonly adding = signal(false);

    /** shows the new algorithm */
    onAdded({ name }: ForecastAlgorithm) {
        this.adding.set(false);
        this.messageService.add({ severity: 'success', summary: 'Toegevoegd', detail: `Algoritme "${name}" is toegevoegd. De volgende voorspellingen worden er ook mee berekend.` });
        this.algorithm.set(name);
        this.choice().reload();
    }

    readonly deleting = signal(false);
    /** the only algorithm cannot be deleted */
    readonly canDelete = computed(() => this.choice().algorithms().length > 1);

    confirmDelete() {
        const name = this.algorithm();
        this.confirmationService.confirm({
            header: 'Opgelet',
            message: `Moet het algoritme "${name}" verwijderd worden? Al zijn voorspellingen en reviews worden ook verwijderd. Dit kan niet ongedaan gemaakt worden.`,
            icon: 'pi pi-exclamation-triangle',
            defaultFocus: 'reject',
            rejectButtonProps: { label: 'Annuleren', severity: 'secondary', outlined: true },
            acceptButtonProps: { label: 'Verwijderen', severity: 'danger' },
            accept: () => this.deleteAlgorithm(name)
        });
    }

    private deleteAlgorithm(name: string) {
        this.deleting.set(true);
        this.forecastService.deleteAlgorithm(name).subscribe({
            next: () => {
                this.deleting.set(false);
                this.messageService.add({ severity: 'success', summary: 'Verwijderd', detail: `Algoritme "${name}" is verwijderd, met zijn voorspellingen en reviews.` });
                this.choice().reload();
            },
            error: (error: HttpErrorResponse) => {
                this.deleting.set(false);
                this.messageService.add({ severity: 'error', summary: 'Niet verwijderd', detail: `Algoritme "${name}" kon niet verwijderd worden (fout ${error.status}).` });
                this.choice().reload();
            }
        });
    }
}

function rulesOf({ homeMatch, awayMatch, nextMatch, booster }: ForecastAlgorithm): RulePoints[] {
    return [
        { title: 'Thuiswedstrijden', explanation: 'Voor elk van de laatste 3 thuiswedstrijden.', rows: matchRows(homeMatch) },
        { title: 'Uitwedstrijden', explanation: 'Voor elk van de laatste 3 uitwedstrijden.', rows: matchRows(awayMatch) },
        {
            title: 'Booster',
            explanation: 'Extra punten voor de 2 recentste thuis- en de 2 recentste uitwedstrijden: erbij bij winst, eraf bij verlies.',
            rows: [
                { label: 'Recentste wedstrijd', points: `± ${booster.firstMatch}` },
                { label: 'Wedstrijd daarvoor', points: `± ${booster.secondMatch}` }
            ]
        },
        {
            title: 'Volgende wedstrijd',
            explanation: 'Voor de wedstrijd die voorspeld wordt.',
            rows: [
                { label: 'Thuis', points: signed(nextMatch.home) },
                { label: 'Uit', points: signed(nextMatch.away) }
            ]
        }
    ];
}

function matchRows(points: MatchPoints): RulePoints['rows'] {
    return [
        { label: 'Gewonnen', points: signed(points.win) },
        { label: 'Gelijk', points: signed(points.draw) },
        { label: 'Verloren', points: signed(points.loss) }
    ];
}

/** e.g. +20, 0 or -10 */
function signed(points: number): string {
    return points > 0 ? `+${points}` : `${points}`;
}
