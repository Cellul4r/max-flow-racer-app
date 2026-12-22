package io.github.cellul4r.max_flow_racer.livesession.application.error.round;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.NotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;

/** The host's game has no round with that number. */
public final class RoundNotFoundException extends NotFoundException {
    @Serial
    private static final long serialVersionUID = 1L;

    public RoundNotFoundException() {
        super(RoundControlRefusal.NO_SUCH_ROUND.message());
    }
}
