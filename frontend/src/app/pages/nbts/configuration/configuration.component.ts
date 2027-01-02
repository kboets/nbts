import { Component, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { of } from 'rxjs';
import { catchError, map, startWith, switchMap } from 'rxjs/operators';
import { TagModule } from 'primeng/tag';
import { DEFAULT_ALGORITHM, ForecastService } from '../../service/forecast.service';
import { HttpErrorService } from '../../service/http-error.service';
import { ForecastAlgorithmComponent } from '../../shared/forecast-algorithm.component';
import { ForecastAlgorithm, MatchPoints } from '../../shared/models/forecastAlgorithm';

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
 * The points of a stored algorithm, per calculation rule. They can only be read.
 */
@Component({
    selector: 'app-configuration',
    standalone: true,
    imports: [TagModule, ForecastAlgorithmComponent],
    templateUrl: './configuration.component.html'
})
export class ConfigurationComponent {
    private forecastService = inject(ForecastService);
    private errorService = inject(HttpErrorService);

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
