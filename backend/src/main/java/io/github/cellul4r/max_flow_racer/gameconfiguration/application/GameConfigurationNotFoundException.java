package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.io.Serial;

public final class GameConfigurationNotFoundException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public GameConfigurationNotFoundException() {
        super("Game configuration not found");
    }
}
