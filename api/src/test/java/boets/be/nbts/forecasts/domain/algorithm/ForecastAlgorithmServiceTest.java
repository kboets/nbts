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
    void storesTheInitialAlgorithmWhenItIsMissing() {
        when(repository.existsById("initial")).thenReturn(false);

        service.storeInitialAlgorithm();

        verify(repository).save(ForecastAlgorithm.initial());
    }

    @Test
    void doesNotOverwriteTheStoredInitialAlgorithm() {
        when(repository.existsById("initial")).thenReturn(true);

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
    void returnsAllStoredAlgorithms() {
        when(repository.findAll(Sort.by("name"))).thenReturn(List.of(ForecastAlgorithm.initial()));

        assertThat(service.getAlgorithms()).containsExactly(ForecastAlgorithm.initial());
    }
}
