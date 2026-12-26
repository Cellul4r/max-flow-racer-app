package io.github.cellul4r.max_flow_racer.account.presentation;

import java.io.IOException;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Looks at the login in front of every controller and ends it when its time
 * is over, so no URL has to know how long a login lasts. It runs before
 * Spring Security, which then sees a visitor without a login.
 */
public final class LoginTimeLimitFilter extends OncePerRequestFilter {
    private final LoginSession loginSession;

    public LoginTimeLimitFilter(LoginSession loginSession) {
        if (loginSession == null) {
            throw new IllegalArgumentException("Login session must not be null");
        }
        this.loginSession = loginSession;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain next)
            throws ServletException, IOException {
        loginSession.endIfOver(request);
        next.doFilter(request, response);
    }
}
