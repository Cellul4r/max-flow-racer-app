package io.github.cellul4r.max_flow_racer.problem.application;

import static io.github.cellul4r.max_flow_racer.problem.domain.SavedProblemFixtures.savedProblem;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.problem.application.gateway.LoadProblemGateway;
import io.github.cellul4r.max_flow_racer.problem.domain.SavedProblem;

class GetProblemUseCaseTest {
    private static final long OWNER = 7;
    private static final long OTHER_OWNER = 8;

    private final LoadProblemGateway gateway = mock(LoadProblemGateway.class);
    private final GetProblemUseCase useCase = new GetProblemUseCase(gateway);

    @Test
    void returnsTheOwnedProblemLookedUpByBothIdAndOwner() {
        SavedProblem owned = savedProblem(15);
        when(gateway.findByIdAndOwnerId(15, OWNER)).thenReturn(Optional.of(owned));

        assertSame(owned, useCase.execute(OWNER, 15));
        verify(gateway).findByIdAndOwnerId(15, OWNER);
    }

    @Test
    void hidesAnotherOwnersProblemLikeAMissingOne() {
        when(gateway.findByIdAndOwnerId(15, OWNER)).thenReturn(Optional.of(savedProblem(15)));
        when(gateway.findByIdAndOwnerId(anyLong(), eq(OTHER_OWNER))).thenReturn(Optional.empty());
        when(gateway.findByIdAndOwnerId(999, OWNER)).thenReturn(Optional.empty());

        var unowned = assertThrows(ProblemNotFoundException.class, () -> useCase.execute(OTHER_OWNER, 15));
        var missing = assertThrows(ProblemNotFoundException.class, () -> useCase.execute(OWNER, 999));

        assertEquals("Problem not found", unowned.getMessage());
        assertEquals(unowned.getMessage(), missing.getMessage());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsInvalidOwnerAndProblemIdsBeforeAccessingTheGateway(long invalidId) {
        var badOwner = assertThrows(InvalidProblemRequestException.class, () -> useCase.execute(invalidId, 15));
        var badProblem = assertThrows(InvalidProblemRequestException.class, () -> useCase.execute(OWNER, invalidId));

        assertEquals("Owner ID must be positive", badOwner.getMessage());
        assertEquals("Problem ID must be positive", badProblem.getMessage());
        verifyNoInteractions(gateway);
    }

    @Test
    void rejectsANullGateway() {
        assertThrows(IllegalArgumentException.class, () -> new GetProblemUseCase(null));
    }
}
