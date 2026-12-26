package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import java.time.Instant;
import java.util.Optional;

import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

import io.github.cellul4r.max_flow_racer.account.application.gateway.LoginsGateway;
import io.github.cellul4r.max_flow_racer.account.domain.LoginLifetime;

/**
 * Reads and touches the logins that Spring Session keeps (V9). It finds none
 * that was deleted or had 30 minutes without activity. Saving only updates a
 * row that is still there, so a login that ended is never brought back.
 */
public final class SpringSessionLoginsAdapter<S extends Session> implements LoginsGateway {
    private final SessionRepository<S> sessions;

    public SpringSessionLoginsAdapter(SessionRepository<S> sessions) {
        if (sessions == null) {
            throw new IllegalArgumentException("Session repository must not be null");
        }
        this.sessions = sessions;
    }

    @Override
    public Optional<LoginLifetime> find(String loginId) {
        return Optional.ofNullable(sessions.findById(loginId)).map(login ->
                new LoginLifetime(login.getCreationTime(), login.getAttribute(EXTENDED) != null));
    }

    @Override
    public void activeAt(String loginId, Instant now) {
        S login = sessions.findById(loginId);
        if (login != null) {
            login.setLastAccessedTime(now);
            sessions.save(login);
        }
    }
}
