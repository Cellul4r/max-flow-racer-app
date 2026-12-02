package io.github.cellul4r.max_flow_racer.gameplay.domain.validation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;

/** Looking up the round's move validation by mode, so callers never branch on the mode. */
class MoveValidationsTest {
    private final MoveValidation guided = (network, previous, move) -> { };
    private final MoveValidation challenge = (network, previous, move) -> { };

    @Test
    void givesEachModeItsOwnValidation() {
        MoveValidations validations = new MoveValidations(Map.of(
                GameMode.GUIDED, guided,
                GameMode.CHALLENGE, challenge));

        assertSame(guided, validations.forMode(GameMode.GUIDED));
        assertSame(challenge, validations.forMode(GameMode.CHALLENGE));
    }

    @Test
    void rejectsAMissingMode() {
        var exception = assertThrows(IllegalArgumentException.class,
                () -> new MoveValidations(Map.of(GameMode.GUIDED, guided)));

        assertEquals("Every game mode needs a move validation; missing: CHALLENGE", exception.getMessage());
    }

    @Test
    void rejectsANullMapOrValidation() {
        Map<GameMode, MoveValidation> withNull = new HashMap<>();
        withNull.put(GameMode.GUIDED, guided);
        withNull.put(GameMode.CHALLENGE, null);

        assertThrows(IllegalArgumentException.class, () -> new MoveValidations(null));
        assertThrows(IllegalArgumentException.class, () -> new MoveValidations(withNull));
    }

    @Test
    void keepsItsOwnCopyOfTheMap() {
        Map<GameMode, MoveValidation> source = new EnumMap<>(GameMode.class);
        source.put(GameMode.GUIDED, guided);
        source.put(GameMode.CHALLENGE, challenge);
        MoveValidations validations = new MoveValidations(source);

        source.put(GameMode.GUIDED, challenge);

        assertSame(guided, validations.forMode(GameMode.GUIDED));
    }

    @Test
    void rejectsANullMode() {
        MoveValidations validations = new MoveValidations(Map.of(
                GameMode.GUIDED, guided,
                GameMode.CHALLENGE, challenge));

        assertThrows(IllegalArgumentException.class, () -> validations.forMode(null));
    }
}
