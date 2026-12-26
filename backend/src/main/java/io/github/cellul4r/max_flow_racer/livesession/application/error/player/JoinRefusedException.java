package io.github.cellul4r.max_flow_racer.livesession.application.error.player;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.ConflictException;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.JoinRefusal;

/** The game exists but the player may not join it now; the reason carries its own sentence and input. */
public final class JoinRefusedException extends ConflictException {
    @Serial
    private static final long serialVersionUID = 1L;

    private final JoinRefusal reason;

    public JoinRefusedException(JoinRefusal reason) {
        super(reason.message(), reason.field());
        this.reason = reason;
    }

    public JoinRefusal reason() {
        return reason;
    }
}
