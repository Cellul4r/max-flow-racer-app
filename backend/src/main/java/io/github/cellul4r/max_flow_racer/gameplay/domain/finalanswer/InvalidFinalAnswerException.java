package io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer;

import java.io.Serial;

/**
 * A final answer that is not well-formed: a flow out of range, or a node or
 * edge that is not in the problem. It is rejected before marking, changes
 * nothing, and is not counted as an incorrect submission (FR-083). The message
 * is safe to show: it never says whether any part is right.
 */
public final class InvalidFinalAnswerException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidFinalAnswerException(String message) {
        super(message);
    }
}
