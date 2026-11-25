package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import static io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;

class GetGameConfigurationUseCaseTest {
    private final LoadGameConfigurationGateway gateway = mock(LoadGameConfigurationGateway.class);
    private final GetGameConfigurationUseCase useCase = new GetGameConfigurationUseCase(gateway);

    @Test
    void readsByBothOwnerAndIdAndHidesUnownedConfigurationsLikeMissingOnes() {
        GameConfiguration owned = stubOwned(gateway, configuration(1, OWNER, 0));
        stubOwned(gateway, configuration(2, OWNER + 1, 0));

        assertSame(owned, useCase.execute(OWNER, 1));
        verify(gateway).findByIdAndOwnerId(1, OWNER);
        var unowned = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.execute(OWNER, 2));
        var missing = assertThrows(GameConfigurationNotFoundException.class, () -> useCase.execute(OWNER, 999));
        assertEquals(unowned.getMessage(), missing.getMessage());
        verify(gateway, never()).findByIdAndOwnerId(2, OWNER + 1);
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
        assertThrows(IllegalArgumentException.class, () -> new GetGameConfigurationUseCase(null));
    }
}
