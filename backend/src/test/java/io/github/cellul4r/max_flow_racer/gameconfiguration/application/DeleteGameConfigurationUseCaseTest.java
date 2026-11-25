package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import static io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures.OWNER;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.DeleteGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;

class DeleteGameConfigurationUseCaseTest {
    private final DeleteGameConfigurationGateway gateway = mock(DeleteGameConfigurationGateway.class);
    private final DeleteGameConfigurationUseCase useCase = new DeleteGameConfigurationUseCase(gateway);

    @Test
    void deletesOnlyTheOwnedConfigurationWithOneOwnerScopedCall() {
        when(gateway.deleteByIdAndOwnerId(1, OWNER)).thenReturn(true);

        useCase.execute(OWNER, 1);

        verify(gateway).deleteByIdAndOwnerId(1, OWNER);
        verifyNoMoreInteractions(gateway);
    }

    @Test
    void deletingUnownedConfigurationsFailsLikeMissingOnesWithoutRemovingAnything() {
        // Another owner's configuration 2 exists; deleting it as OWNER must not match it.
        when(gateway.deleteByIdAndOwnerId(2, OWNER + 1)).thenReturn(true);

        var unowned = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.execute(OWNER, 2));
        var missing = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.execute(OWNER, 999));

        assertEquals(unowned.getMessage(), missing.getMessage());
        verify(gateway).deleteByIdAndOwnerId(2, OWNER);
        verify(gateway).deleteByIdAndOwnerId(999, OWNER);
        verify(gateway, never()).deleteByIdAndOwnerId(2, OWNER + 1);
        verifyNoMoreInteractions(gateway);
    }

    @Test
    void storageFailuresPropagateUnchangedWithExactlyOneDeleteAttempt() {
        var failure = new IllegalStateException("Storage failed");
        when(gateway.deleteByIdAndOwnerId(1, OWNER)).thenThrow(failure);

        RuntimeException thrown = assertThrows(IllegalStateException.class, () -> useCase.execute(OWNER, 1));

        assertSame(failure, thrown);
        verify(gateway, times(1)).deleteByIdAndOwnerId(1, OWNER);
        verifyNoMoreInteractions(gateway);
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsInvalidCallerAndConfigurationIdsBeforeAccessingTheGateway(long invalidId) {
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.execute(invalidId, 1));
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.execute(OWNER, invalidId));
        verifyNoInteractions(gateway);
    }

    @Test
    void rejectsANullGateway() {
        assertThrows(IllegalArgumentException.class, () -> new DeleteGameConfigurationUseCase(null));
    }
}
