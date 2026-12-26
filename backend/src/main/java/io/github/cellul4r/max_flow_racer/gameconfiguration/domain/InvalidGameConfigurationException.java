package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import java.io.Serial;
import java.util.Optional;

/**
 * A game configuration that breaks a rule. A rule the host can break names the field it is about,
 * as the configuration names it (for example {@code title} or {@code rounds[1].timeLimitMinutes}),
 * and says what to do in the host's words, the same sentence the editor's form shows. A mistake
 * only a program can make, such as rounds not numbered from 1, has no field and plain developer wording.
 */
public final class InvalidGameConfigurationException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    /** The field the host can fix, or null for a programming mistake. */
    private final String field;

    public InvalidGameConfigurationException(String message) {
        this(message, null);
    }

    private InvalidGameConfigurationException(String message, String field) {
        super(message);
        this.field = field;
    }

    /** A rule the host broke in one field, with the sentence to show under it. */
    public static InvalidGameConfigurationException inField(String field, String message) {
        return new InvalidGameConfigurationException(message, field);
    }

    public Optional<String> field() {
        return Optional.ofNullable(field);
    }
}
