package io.github.cellul4r.max_flow_racer.account.application.error;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.account.domain.PasswordProblem;

/** The new password breaks a rule. Its message is the sentence for that rule, never what was typed. */
public final class InvalidNewPasswordException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidNewPasswordException(PasswordProblem problem) {
        super(problem.message());
    }
}
