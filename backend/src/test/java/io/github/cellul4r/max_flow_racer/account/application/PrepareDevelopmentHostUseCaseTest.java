package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class PrepareDevelopmentHostUseCaseTest {
    private final List<Long> asked = new ArrayList<>();
    private boolean databaseIsDown;

    private final PrepareDevelopmentHostUseCase useCase = new PrepareDevelopmentHostUseCase(accountId -> {
        asked.add(accountId);
        if (databaseIsDown) {
            throw new IllegalStateException("No connection");
        }
    });

    /** The frontend sends its number with every request, and one look in the database is enough. */
    @Test
    void eachHostIsPreparedOnce() {
        useCase.execute(1);
        useCase.execute(1);
        useCase.execute(7);
        useCase.execute(1);

        assertEquals(List.of(1L, 7L), asked);
    }

    @Test
    void aFailureIsTriedAgain() {
        databaseIsDown = true;
        assertThrows(IllegalStateException.class, () -> useCase.execute(1));
        databaseIsDown = false;

        useCase.execute(1);

        assertEquals(List.of(1L, 1L), asked);
    }

    @Test
    void refusesAMissingGateway() {
        assertThrows(IllegalArgumentException.class, () -> new PrepareDevelopmentHostUseCase(null));
    }
}
