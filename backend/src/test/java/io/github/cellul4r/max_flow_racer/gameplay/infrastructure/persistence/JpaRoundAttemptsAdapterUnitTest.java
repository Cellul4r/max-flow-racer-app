package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.AttemptClosing;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.repository.PlayerAttemptJpaRepository;

/** The checks that need no database; the statements run in JpaRoundAttemptsAdapterTest. */
class JpaRoundAttemptsAdapterUnitTest {

    private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
    private static final AttemptClosing TIMED_OUT = new AttemptClosing(7, AttemptStatus.TIMEOUT, 0);

    private final PlayerAttemptJpaRepository repository = mock(PlayerAttemptJpaRepository.class);
    private final JpaRoundAttemptsAdapter adapter = new JpaRoundAttemptsAdapter(repository);

    @Test
    void needsItsRepository() {
        assertThrows(IllegalArgumentException.class, () -> new JpaRoundAttemptsAdapter(null));
    }

    @Test
    void closingNothingWritesNothing() {
        adapter.close(1, List.of(), NOW);

        verifyNoInteractions(repository);
    }

    @Test
    void missingOrRepeatedClosingsAreRejectedBeforeAnyWrite() {
        assertThrows(IllegalArgumentException.class, () -> adapter.close(1, null, NOW));
        assertThrows(IllegalArgumentException.class, () -> adapter.close(1, List.of(TIMED_OUT), null));
        assertThrows(IllegalArgumentException.class, () -> adapter.close(1, Arrays.asList(TIMED_OUT, null), NOW));
        assertThrows(IllegalArgumentException.class, () -> adapter.close(1, List.of(TIMED_OUT,
                new AttemptClosing(7, AttemptStatus.VERIFIED_FINISHED, 500)), NOW));

        verifyNoInteractions(repository);
    }

    @Test
    void closingFewerAttemptsThanListedFails() {
        when(repository.closeInRound(anyLong(), any(), any(), any(), any())).thenReturn(0);

        assertThrows(IllegalStateException.class, () -> adapter.close(1, List.of(TIMED_OUT), NOW));
    }
}
