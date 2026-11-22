package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RoundConfigurationTest {

    @Test
    void acceptsMinimumPositiveIdsRoundNumberAndDuration() {
        var round = new RoundConfiguration(1, 1, 1, 1);

        assertEquals(1, round.configurationId());
        assertEquals(1, round.roundNumber());
        assertEquals(1, round.problemId());
        assertEquals(1, round.timeLimitMinutes());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 5, 7, 45, 90, Integer.MAX_VALUE})
    void acceptsCustomPositiveMinutesAndMaximumIds(int minutes) {
        var round = new RoundConfiguration(Long.MAX_VALUE, 3, Long.MAX_VALUE, minutes);

        assertEquals(minutes, round.timeLimitMinutes());
        assertEquals(Long.MAX_VALUE, round.configurationId());
        assertEquals(Long.MAX_VALUE, round.problemId());
    }

    @ParameterizedTest
    @CsvSource({
            "0, 1, 1, 7", "-1, 1, 1, 7", "-9223372036854775808, 1, 1, 7",
            "1, 0, 1, 7", "1, -1, 1, 7", "1, 4, 1, 7", "1, 2147483647, 1, 7",
            "1, 1, 0, 7", "1, 1, -1, 7", "1, 1, -9223372036854775808, 7",
            "1, 1, 1, 0", "1, 1, 1, -1", "1, 1, 1, -2147483648"
    })
    void rejectsInvalidIdsRoundNumbersAndDurations(long configurationId, int roundNumber,
                                                  long problemId, int minutes) {
        assertThrows(IllegalArgumentException.class,
                () -> new RoundConfiguration(configurationId, roundNumber, problemId, minutes));
    }
}
