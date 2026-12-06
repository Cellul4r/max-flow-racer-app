package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** An attempt's own counters as they are saved: revision, status, wrong final answers, and finish time. */
class AttemptProgressTest {
    private static final Optional<Instant> FINISHED = Optional.of(Instant.parse("2026-12-06T10:15:30Z"));

    @Test
    void keepsTheSavedCounters() {
        var progress = new AttemptProgress(7, AttemptStatus.VERIFIED_FINISHED, 2, FINISHED);

        assertEquals(7, progress.revision());
        assertEquals(AttemptStatus.VERIFIED_FINISHED, progress.status());
        assertEquals(2, progress.incorrectFinalSubmissions());
        assertEquals(FINISHED, progress.finishedAt());
    }

    @ParameterizedTest
    @EnumSource(value = AttemptStatus.class, names = "VERIFIED_FINISHED", mode = EnumSource.Mode.EXCLUDE)
    void onlyAVerifiedFinishHasAFinishTime(AttemptStatus status) {
        assertEquals(Optional.empty(), new AttemptProgress(1, status, 0, Optional.empty()).finishedAt());
        assertThrows(IllegalArgumentException.class, () -> new AttemptProgress(1, status, 0, FINISHED));
    }

    @Test
    void aVerifiedFinishNeedsItsFinishTime() {
        assertThrows(IllegalArgumentException.class,
                () -> new AttemptProgress(1, AttemptStatus.VERIFIED_FINISHED, 0, Optional.empty()));
    }

    @Test
    void rejectsNegativeCountsAndMissingParts() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AttemptProgress(-1, AttemptStatus.SOLVING, 0, Optional.empty())),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AttemptProgress(0, AttemptStatus.SOLVING, -1, Optional.empty())),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AttemptProgress(0, null, 0, Optional.empty())),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new AttemptProgress(0, AttemptStatus.SOLVING, 0, null)));
    }
}
