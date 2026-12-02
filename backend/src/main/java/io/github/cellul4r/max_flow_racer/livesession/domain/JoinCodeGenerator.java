package io.github.cellul4r.max_flow_racer.livesession.domain;

/** Draws join codes for new sessions; uniqueness is checked when the session is saved. */
public interface JoinCodeGenerator {

    JoinCode next();
}
