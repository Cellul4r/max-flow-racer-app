package io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer;

/**
 * The three parts of a final answer, in the order they are marked. A wrong
 * answer names only the first part that failed, never the move, edge, or
 * correct value (FR-075): naming more would turn repeated final submissions
 * into a move-by-move checker, which is what Guided Mode is for.
 */
public enum FinalAnswerFailure {
    MOVES("One of your moves is incorrect."),
    FLOW("The flow is not maximum."),
    CUT("The cut is not a minimum cut.");

    private final String message;

    FinalAnswerFailure(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }
}
