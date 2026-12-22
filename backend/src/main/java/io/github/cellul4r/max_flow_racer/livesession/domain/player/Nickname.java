package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import java.util.Locale;
import java.util.Optional;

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
        problemWith(value).ifPresent(problem -> {
            throw new IllegalArgumentException(problem == NicknameProblem.CONTROL_CHARACTER
                    ? "Nickname must not contain control characters"
                    : "Nickname must be 1 to " + MAX_LENGTH + " characters");
        });
    }

    /** The nickname as typed, with the spaces around it removed. */
    public static Nickname of(String raw) {
        return new Nickname(raw == null ? null : raw.strip());
    }

    /**
     * Which rule the typed nickname breaks, after trimming; empty when it is
     * valid. The single home of the nickname rules.
     */
    public static Optional<NicknameProblem> problemWith(String raw) {
        String value = raw == null ? "" : raw.strip();
        int length = value.codePointCount(0, value.length());
        if (length == 0) {
            return Optional.of(NicknameProblem.EMPTY);
        }
        if (length > MAX_LENGTH) {
            return Optional.of(NicknameProblem.TOO_LONG);
        }
        if (value.codePoints().anyMatch(Character::isISOControl)) {
            return Optional.of(NicknameProblem.CONTROL_CHARACTER);
        }
        return Optional.empty();
    }

    /** Whether the two nicknames are the same when case is ignored ("Alex" and "aLEX"). */
    public boolean sameAs(Nickname other) {
        return key().equals(other.key());
    }

    private String key() {
        return value.toLowerCase(Locale.ROOT);
    }
}
