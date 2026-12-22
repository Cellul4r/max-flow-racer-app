package io.github.cellul4r.max_flow_racer.livesession.application.error.player;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.InvalidInputException;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NicknameProblem;

/** A player typed something unusable; the sentence belongs under that input. */
public final class InvalidPlayerInputException extends InvalidInputException {
    @Serial
    private static final long serialVersionUID = 1L;

    private InvalidPlayerInputException(String message, String field) {
        super(message, field);
    }

    /** The PIN is not 6 digits. */
    public static InvalidPlayerInputException joinCode() {
        return new InvalidPlayerInputException("Enter the 6-digit game PIN.", "joinCode");
    }

    /** The nickname breaks a rule; the problem carries its own sentence. */
    public static InvalidPlayerInputException nickname(NicknameProblem problem) {
        return new InvalidPlayerInputException(problem.message(), "nickname");
    }

    /** No avatar was sent. */
    public static InvalidPlayerInputException avatarMissing() {
        return new InvalidPlayerInputException("Choose an avatar.", "avatar");
    }
}
