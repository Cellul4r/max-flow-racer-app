package io.github.cellul4r.max_flow_racer.livesession.application.error;

import java.io.Serial;
import java.util.Optional;

/**
 * The root of every live-session error. Its message is a full sentence the
 * frontend shows as it is; {@link #field()} names the request input the
 * sentence belongs under, when it is about one input.
 *
 * <p>Errors are grouped into plain-Java categories ({@link InvalidInputException},
 * {@link SeatRequiredException}, {@link NotFoundException},
 * {@link ConflictException}, {@link UnavailableException}). The web layer
 * maps each category to an HTTP status once, so a new error only picks its
 * category and needs no handler change. The class is sealed, so the compiler
 * refuses an error that skips a category; the categories are non-sealed, so
 * new errors can extend them freely.
 */
public abstract sealed class LiveSessionException extends RuntimeException
        permits InvalidInputException, SeatRequiredException, NotFoundException, ConflictException,
        UnavailableException {
    @Serial
    private static final long serialVersionUID = 1L;

    private final String field;

    protected LiveSessionException(String message) {
        this(message, null);
    }

    protected LiveSessionException(String message, String field) {
        super(message);
        this.field = field;
    }

    /** The request input this error is about, such as {@code nickname}; empty when it is about none. */
    public Optional<String> field() {
        return Optional.ofNullable(field);
    }
}
