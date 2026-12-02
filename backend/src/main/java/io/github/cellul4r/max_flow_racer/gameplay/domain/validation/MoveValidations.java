package io.github.cellul4r.max_flow_racer.gameplay.domain.validation;

import java.util.EnumMap;
import java.util.Map;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;

/**
 * The move validation for each game mode, so a use case asks for the round's
 * validation instead of branching on the mode. A new mode needs only a new
 * entry. Every mode must have one, so a lookup never comes back empty.
 */
public final class MoveValidations {
    private final Map<GameMode, MoveValidation> byMode;

    public MoveValidations(Map<GameMode, MoveValidation> byMode) {
        if (byMode == null) {
            throw new IllegalArgumentException("Move validations must not be null");
        }
        for (GameMode mode : GameMode.values()) {
            if (!byMode.containsKey(mode)) {
                throw new IllegalArgumentException("Every game mode needs a move validation; missing: " + mode);
            }
            if (byMode.get(mode) == null) {
                throw new IllegalArgumentException("Move validations must not be null");
            }
        }
        this.byMode = new EnumMap<>(byMode);
    }

    public MoveValidation forMode(GameMode mode) {
        if (mode == null) {
            throw new IllegalArgumentException("Game mode must not be null");
        }
        return byMode.get(mode);
    }
}
