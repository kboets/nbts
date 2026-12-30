package boets.be.nbts.forecasts.domain.algorithm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
    void returnsTheAlgorithmStoredUnderTheName() {
        when(repository.findById("initial")).thenReturn(Optional.of(ForecastAlgorithm.initial()));

        assertThat(service.getAlgorithm("initial")).isEqualTo(ForecastAlgorithm.initial());
    }

    @Test
    void failsForAnUnknownAlgorithm() {
        when(repository.findById("other")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAlgorithm("other"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("other");
    }
}
