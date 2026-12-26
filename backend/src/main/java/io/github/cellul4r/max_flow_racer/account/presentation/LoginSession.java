package io.github.cellul4r.max_flow_racer.account.presentation;

import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Remembers who is logged in in a browser. Spring Security reads it back on
 * every later request, and Spring Session keeps it in the database and gives
 * the browser its cookie.
 */
public final class LoginSession {
    private final SecurityContextRepository logins = new HttpSessionSecurityContextRepository();

    /**
     * Starts a login. An earlier one in this browser ends first, so every
     * login has a new ID, and one that somebody knew before is worthless. Only
     * the account's ID is remembered, as the login's name.
     */
    public void start(long accountId, HttpServletRequest request, HttpServletResponse response) {
        end(request);
        var login = UsernamePasswordAuthenticationToken.authenticated(Long.toString(accountId), null, List.of());
        logins.saveContext(new SecurityContextImpl(login), request, response);
    }

    /** Ends this browser's login, if it has one, and deletes its cookie. */
    public void end(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}
