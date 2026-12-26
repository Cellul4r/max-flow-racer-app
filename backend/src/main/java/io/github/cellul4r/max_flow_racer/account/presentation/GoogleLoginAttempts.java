package io.github.cellul4r.max_flow_racer.account.presentation;

import java.time.Duration;

import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Remembers in the browser's session that it went to Google, until it comes
 * back. A visitor gets a session only for this, so theirs is forgotten soon;
 * the login of someone who is logged in keeps its own time.
 */
public final class GoogleLoginAttempts implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {
    private static final Duration LONGEST = Duration.ofMinutes(10);

    private final AuthorizationRequestRepository<OAuth2AuthorizationRequest> attempts =
            new HttpSessionOAuth2AuthorizationRequestRepository();

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest attempt, HttpServletRequest request,
            HttpServletResponse response) {
        boolean visitor = request.getSession(false) == null;
        attempts.saveAuthorizationRequest(attempt, request, response);
        if (visitor) {
            request.getSession().setMaxInactiveInterval(Math.toIntExact(LONGEST.toSeconds()));
        }
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return attempts.loadAuthorizationRequest(request);
    }

    /** An attempt works once. */
    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
            HttpServletResponse response) {
        return attempts.removeAuthorizationRequest(request, response);
    }
}
