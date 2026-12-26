package io.github.cellul4r.max_flow_racer.account.application.gateway;

import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.account.domain.LoginLifetime;

/** The logins that are saved now, each found by its own ID and not by a request's cookie. */
public interface LoginsGateway {
    /** The attribute of a login that was extended, set by the browser's own request. */
    String EXTENDED = "extended";

    /**
     * How long this login lasts, or empty when it already ended: by logging
     * out, after 30 minutes without activity, or with a changed password.
     */
    Optional<LoginLifetime> find(String loginId);

    /** Starts the 30 minutes without activity again. A login that ended in the meantime stays ended. */
    void activeAt(String loginId, Instant now);
}
