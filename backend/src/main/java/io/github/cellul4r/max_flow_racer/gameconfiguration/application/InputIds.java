package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;

/** Structural checks on caller-supplied identifiers, shared by the configuration use cases. */
final class InputIds {
    private InputIds() {
    }

    static void requirePositive(long id, String name) {
        if (id <= 0) {
            throw new InvalidGameConfigurationException(name + " must be positive");
        }
    }
}
