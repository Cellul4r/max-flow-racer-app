package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;

/**
 * A well-formed move that is mathematically wrong, in Guided Mode only. It is
 * separate from {@link InvalidMoveException} so callers can tell "fix your
 * input" from "rethink your move". The move is not saved and costs no penalty
 * (FR-066, FR-079).
 */
public final class IncorrectMoveException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    private final transient IncorrectMove incorrectMove;

    public IncorrectMoveException(IncorrectMove incorrectMove) {
        super(incorrectMove.message());
        this.incorrectMove = incorrectMove;
    }

    public IncorrectMove incorrectMove() {
        return incorrectMove;
    }
}
