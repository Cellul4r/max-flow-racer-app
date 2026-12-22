package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import java.util.regex.Pattern;

/**
 * The PIN players type to join a session (FR-030): exactly 6 ASCII digits,
 * like Kahoot and Wayground, from 000000 to 999999 (1,000,000 codes). A
 * leading 0 is part of the code, so it is always text, never a number: the
 * API sends it as a JSON string and the frontend reads it from a text input.
 * A code is unique only among unfinished sessions; that check belongs to
 * persistence.
 */
public record JoinCode(String value) {

    private static final Pattern SIX_DIGITS = Pattern.compile("[0-9]{6}");

    public JoinCode {
        if (value == null || !SIX_DIGITS.matcher(value).matches()) {
            throw new IllegalArgumentException("Join code must be 6 digits");
        }
    }
}
