package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

/** The hosts' logins, which another module keeps (HOST-AUTH HA-4). */
public interface HostLoginsGateway {

    /** Whether the login is still valid. Asking doesn't count as activity of the host. */
    boolean isLoggedIn(String loginId);

    /** The same, and it counts as activity of the host. It can't make a login last longer than its 8 or 10 hours. */
    boolean keepLoggedIn(String loginId);
}
