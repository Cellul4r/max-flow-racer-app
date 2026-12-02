package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import java.io.Serial;

public final class InvalidGameConfigurationException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidGameConfigurationException(String message) {
        super(message);
    }
}
