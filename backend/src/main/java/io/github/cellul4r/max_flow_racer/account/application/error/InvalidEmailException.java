package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.account.domain.EmailProblem;

/** The typed email can't be one. Its message is the sentence for the broken rule, never what was typed. */
public final class InvalidEmailException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidEmailException(EmailProblem problem) {
        super(problem.message());
    }
}
