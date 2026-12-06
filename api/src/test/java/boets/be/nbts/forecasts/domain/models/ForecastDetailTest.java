package boets.be.nbts.forecasts.domain.models;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ForecastDetailTest {

    @Test
    void recalculatesFromOwnPointsWhenOpponentScoreChanges() {
        ForecastDetail detail = new ForecastDetail(LocalDate.of(2026, 1, 8), "A", "A", "B",
                30, 10, 40, null, 40, "<p>Calculation</p>");

        ForecastDetail first = detail.withTotalOpponentPoints(55);
        ForecastDetail updated = first.withTotalOpponentPoints(-10);

        assertThat(first.totalPoints()).isEqualTo(-15);
        assertThat(updated.totalOpponentPoints()).isEqualTo(-10);
        assertThat(updated.totalPoints()).isEqualTo(50);
        assertThat(updated.calculationHtml()).isEqualTo("<p>Calculation</p>");
        assertThat(detail.totalOpponentPoints()).isNull();
    }
}
