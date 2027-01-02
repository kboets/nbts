package boets.be.nbts.forecasts.domain.algorithm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ForecastAlgorithmServiceTest {

    @Mock
    private ForecastAlgorithmRepository repository;

    @InjectMocks
    private ForecastAlgorithmService service;

    @Test
    void storesTheInitialAlgorithmWhenThereIsNone() {
        when(repository.count()).thenReturn(0L);

        service.storeInitialAlgorithm();

        verify(repository).save(ForecastAlgorithm.initial());
    }

    @Test
    void storesNothingWhenThereIsAnAlgorithm() {
        when(repository.count()).thenReturn(1L);

        service.storeInitialAlgorithm();

        verify(repository, never()).save(any());
    }

    @Test
    void returnsTheAlgorithmWithTheGivenName() {
        when(repository.findById("initial")).thenReturn(Optional.of(ForecastAlgorithm.initial()));
        when(repository.findById("unknown")).thenReturn(Optional.empty());

        assertThat(service.getAlgorithm("initial")).contains(ForecastAlgorithm.initial());
        assertThat(service.getAlgorithm("unknown")).isEmpty();
    }

    @Test
    void usesTheInitialAlgorithmByDefaultOrTheFirstWhenItIsDeleted() {
        ForecastAlgorithm initial = ForecastAlgorithm.initial();
        when(repository.findAll(Sort.by("name")))
                .thenReturn(List.of(named("form"), initial))
                .thenReturn(List.of(named("form"), named("other")))
                .thenReturn(List.of());

        assertThat(service.nameOrDefault("other")).isEqualTo("other");
        assertThat(service.nameOrDefault(null)).isEqualTo("initial");
        assertThat(service.nameOrDefault(null)).isEqualTo("form");
        assertThat(service.nameOrDefault(null)).isEqualTo("initial");
    }

    private static ForecastAlgorithm named(String name) {
        ForecastAlgorithm initial = ForecastAlgorithm.initial();
        return new ForecastAlgorithm(name, initial.homeMatch(), initial.awayMatch(), initial.nextMatch(), initial.booster());
    }

    @Test
    void returnsAllStoredAlgorithms() {
        when(repository.findAll(Sort.by("name"))).thenReturn(List.of(ForecastAlgorithm.initial()));

        assertThat(service.getAlgorithms()).containsExactly(ForecastAlgorithm.initial());
    }
}
