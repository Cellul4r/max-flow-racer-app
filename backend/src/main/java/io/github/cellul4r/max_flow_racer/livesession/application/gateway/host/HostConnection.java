package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

/** An open live connection of a host page, and the login it was opened with (HOST-AUTH HA-4). */
public record HostConnection(String connectionId, String loginId) {
    public HostConnection {
        if (connectionId == null || loginId == null) {
            throw new IllegalArgumentException("A host connection needs its ID and its login");
        }
    }
}
