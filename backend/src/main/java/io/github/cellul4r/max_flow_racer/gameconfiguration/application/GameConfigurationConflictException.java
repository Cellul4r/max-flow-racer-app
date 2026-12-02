package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.io.Serial;

public final class GameConfigurationConflictException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public GameConfigurationConflictException(String message) {
        super(message);
    }
}
