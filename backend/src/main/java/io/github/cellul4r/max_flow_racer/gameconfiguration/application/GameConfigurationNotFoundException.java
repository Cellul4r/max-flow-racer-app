package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

public final class GameConfigurationNotFoundException extends RuntimeException {
    public GameConfigurationNotFoundException() {
        super("Game configuration not found");
    }
}
