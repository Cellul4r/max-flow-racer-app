package io.github.cellul4r.max_flow_racer.account.presentation;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Google also gives us a key to ask more about the person. We never do, so
 * nothing keeps it. By default Spring would keep everyone's in memory.
 */
public final class ForgottenGoogleKeys implements OAuth2AuthorizedClientRepository {

    @Override
    public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String client, Authentication person,
            HttpServletRequest request) {
        return null;
    }

    @Override
    public void saveAuthorizedClient(OAuth2AuthorizedClient key, Authentication person, HttpServletRequest request,
            HttpServletResponse response) {
        // Forgotten on purpose.
    }

    @Override
    public void removeAuthorizedClient(String client, Authentication person, HttpServletRequest request,
            HttpServletResponse response) {
        // There is never one.
    }
}
