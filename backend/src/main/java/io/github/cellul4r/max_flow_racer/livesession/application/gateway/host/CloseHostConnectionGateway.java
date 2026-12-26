package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

/** Closes the live connection of a host page. */
public interface CloseHostConnectionGateway {

    /** Tells the page to log in, and closes its connection. */
    void loginEnded(String connectionId);
}
