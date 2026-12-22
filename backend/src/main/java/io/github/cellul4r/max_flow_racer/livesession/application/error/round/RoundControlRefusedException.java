package io.github.cellul4r.max_flow_racer.livesession.application.error.round;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.ConflictException;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;

/** The host may not start or end this round now; the reason carries the sentence the host sees. */
public final class RoundControlRefusedException extends ConflictException {
    @Serial
    private static final long serialVersionUID = 1L;

    private final RoundControlRefusal reason;

    public RoundControlRefusedException(RoundControlRefusal reason) {
        super(reason.message());
        this.reason = reason;
    }

    public RoundControlRefusal reason() {
        return reason;
    }
}
