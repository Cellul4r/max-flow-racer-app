package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import static io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;

class ListGameConfigurationsUseCaseTest {
    private final LoadGameConfigurationGateway gateway = mock(LoadGameConfigurationGateway.class);
    private final ListGameConfigurationsUseCase useCase = new ListGameConfigurationsUseCase(gateway);

    @Test
    void listsOwnedConfigurationsInGatewayOrderWithAnImmutableDefensiveCopy() {
        GameConfiguration second = configuration(9, OWNER, 0);
        GameConfiguration first = configuration(1, OWNER, 0);
        var gatewayList = new ArrayList<>(List.of(second, first));
        when(gateway.findAllByOwnerId(OWNER)).thenReturn(gatewayList);

        List<GameConfiguration> result = useCase.execute(OWNER);

        assertEquals(List.of(second, first), result);
        verify(gateway).findAllByOwnerId(OWNER);
        gatewayList.clear();
        assertEquals(List.of(second, first), result);
        assertThrows(UnsupportedOperationException.class, result::clear);
        List<GameConfiguration> empty = useCase.execute(999);
        assertTrue(empty.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> empty.add(first));
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsInvalidOwnerIdsBeforeAccessingTheGateway(long invalidId) {
        assertThrows(InvalidGameConfigurationException.class, () -> useCase.execute(invalidId));
        verifyNoInteractions(gateway);
    }

    @Test
    void rejectsANullGateway() {
        assertThrows(IllegalArgumentException.class, () -> new ListGameConfigurationsUseCase(null));
    }
}
