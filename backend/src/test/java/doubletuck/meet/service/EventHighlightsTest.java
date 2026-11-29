package doubletuck.meet.service;

import doubletuck.meet.dto.EventHighlightsResponse.Spread;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class EventHighlightsTest {

    @Test
    void testSpread_InterpolatesQuartiles() {
        Spread spread = EventHighlights.spread(Arrays.asList(5.0, 3.0, null, 4.0, 6.0));

        assertThat(spread).isNotNull();
        assertThat(spread.count()).isEqualTo(4);
        assertThat(spread.min()).isEqualTo(3.0);
        assertThat(spread.q1()).isEqualTo(3.75);
        assertThat(spread.median()).isEqualTo(4.5);
        assertThat(spread.q3()).isEqualTo(5.25);
        assertThat(spread.max()).isEqualTo(6.0);
        assertThat(spread.values()).containsExactly(3.0, 4.0, 5.0, 6.0);
    }

    @Test
    void testSpread_LargeField_LeavesOutTheValues() {
        List<Double> values = new ArrayList<>(IntStream.rangeClosed(1, EventHighlights.SMALL_FIELD)
                .mapToObj(i -> (double) i).toList());

        Spread spread = EventHighlights.spread(values);

        assertThat(spread).isNotNull();
        assertThat(spread.median()).isEqualTo(10.5);
        assertThat(spread.values()).isNull();
    }

    @Test
    void testSpread_NoValues_None() {
        assertThat(EventHighlights.spread(Arrays.asList(null, null))).isNull();
    }
}
