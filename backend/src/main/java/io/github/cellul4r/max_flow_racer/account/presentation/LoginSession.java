package io.github.cellul4r.max_flow_racer.account.presentation;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

import io.github.cellul4r.max_flow_racer.account.application.gateway.LoginsGateway;
import io.github.cellul4r.max_flow_racer.account.domain.LoginLifetime;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Remembers who is logged in in a browser, and ends the login when its
 * {@link LoginLifetime} is over. Spring Security reads it back on every later
 * request, and Spring Session keeps it in the database and gives the browser
 * its cookie.
 */
public final class LoginSession {
    private final SecurityContextRepository logins = new HttpSessionSecurityContextRepository();
    private final Clock clock;

    public LoginSession(Clock clock) {
        if (clock == null) {
            throw new IllegalArgumentException("Clock must not be null");
        }
        this.clock = clock;
    }

    /**
     * Starts a login. An earlier one in this browser ends first, so every
     * login has a new ID, and one that somebody knew before is worthless. Only
     * the account's ID is remembered, as the login's name.
     */
    public LoginLifetime start(long accountId, HttpServletRequest request, HttpServletResponse response) {
        end(request);
        var login = UsernamePasswordAuthenticationToken.authenticated(Long.toString(accountId), null, List.of());
        logins.saveContext(new SecurityContextImpl(login), request, response);
        HttpSession session = request.getSession();
        session.setMaxInactiveInterval(Math.toIntExact(LoginLifetime.WITHOUT_ACTIVITY.toSeconds()));
        return lifetimeOf(session);
    }

    /** How long this browser's login lasts. Only for someone who is logged in. */
    public LoginLifetime lifetimeOf(HttpServletRequest request) {
        return lifetimeOf(request.getSession(false));
    }

    /** Extends this browser's login, once. Only for someone who is logged in. */
    public LoginLifetime extend(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        session.setAttribute(LoginsGateway.EXTENDED, true);
        return lifetimeOf(session);
    }

    /** Ends this browser's login when its time is over, however active the person is. */
    public void endIfOver(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null && lifetimeOf(session).isOverAt(clock.instant())) {
            session.invalidate();
        }
    }

    /** Ends this browser's login, if it has one, and deletes its cookie. */
    public void end(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    /** Forgets a visitor's attempt to log in. Whoever is logged in stays logged in. */
    public void endUnlessLoggedIn(HttpServletRequest request) {
        if (!logins.containsContext(request)) {
            end(request);
        }
    }

    private static LoginLifetime lifetimeOf(HttpSession session) {
        return new LoginLifetime(Instant.ofEpochMilli(session.getCreationTime()),
                session.getAttribute(LoginsGateway.EXTENDED) != null);
    }
}
