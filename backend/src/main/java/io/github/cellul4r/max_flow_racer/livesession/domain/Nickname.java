package io.github.cellul4r.max_flow_racer.livesession.domain;

import java.util.Locale;

/**
 * A player's name in one session (FR-003), Kahoot-style: 1 to
 * {@value #MAX_LENGTH} characters after trimming, counted as Unicode code
 * points so an emoji counts as one. Control characters such as line breaks
 * are refused. Uniqueness within a session ignores case; see
 * {@link #sameAs(Nickname)}.
 */
public record Nickname(String value) {
    public static final int MAX_LENGTH = 15;

    public Nickname {
        if (value == null || !value.equals(value.strip())) {
            throw new IllegalArgumentException("Nickname must be 1 to " + MAX_LENGTH + " characters");
        }
        int length = value.codePointCount(0, value.length());
        if (length < 1 || length > MAX_LENGTH) {
            throw new IllegalArgumentException("Nickname must be 1 to " + MAX_LENGTH + " characters");
        }
        if (value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Nickname must not contain control characters");
        }
    }

    /** The nickname as typed, with the spaces around it removed. */
    public static Nickname of(String raw) {
        return new Nickname(raw == null ? null : raw.strip());
    }

    /** Whether the two nicknames are the same when case is ignored ("Alex" and "aLEX"). */
    public boolean sameAs(Nickname other) {
        return key().equals(other.key());
    }

    private String key() {
        return value.toLowerCase(Locale.ROOT);
    }
}
