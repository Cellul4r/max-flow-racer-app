package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.WHISTLE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

class AttemptSummaryTest {

    @Test
    void aVerifiedFinishHasItsFinishTime() {
        assertDoesNotThrow(() -> new AttemptSummary(7, AttemptStatus.VERIFIED_FINISHED, 2, Optional.of(WHISTLE)));
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptSummary(7, AttemptStatus.VERIFIED_FINISHED, 0, Optional.empty()));
    }

    @ParameterizedTest
    @EnumSource(value = AttemptStatus.class, names = "VERIFIED_FINISHED", mode = EnumSource.Mode.EXCLUDE)
    void anyOtherStatusHasNoFinishTime(AttemptStatus status) {
        assertDoesNotThrow(() -> new AttemptSummary(7, status, 1, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new AttemptSummary(7, status, 1, Optional.of(WHISTLE)));
    }

    @Test
    void badValuesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptSummary(0, AttemptStatus.SOLVING, 0, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new AttemptSummary(7, null, 0, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new AttemptSummary(7, AttemptStatus.SOLVING, 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptSummary(7, AttemptStatus.SOLVING, -1, Optional.empty()));
    }
}
