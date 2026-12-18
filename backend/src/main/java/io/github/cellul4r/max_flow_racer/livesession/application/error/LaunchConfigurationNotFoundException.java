package io.github.cellul4r.max_flow_racer.livesession.application.error;

import java.io.Serial;

/** The configuration to launch is missing or owned by someone else; both look the same. */
public final class LaunchConfigurationNotFoundException extends NotFoundException {
    @Serial
    private static final long serialVersionUID = 1L;

    public LaunchConfigurationNotFoundException() {
        super("We couldn't find that game configuration.");
    }
}
