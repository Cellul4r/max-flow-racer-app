package io.github.cellul4r.max_flow_racer.account.presentation;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;

/** We never ask Google anything else about a person, so nobody's key may lie around. */
class ForgottenGoogleKeysTest {
    @Test
    void nothingKeepsAKey() {
        var keys = new ForgottenGoogleKeys();
        var kim = new TestingAuthenticationToken("kim", null);
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();

        keys.saveAuthorizedClient(mock(OAuth2AuthorizedClient.class), kim, request, response);

        assertNull(keys.loadAuthorizedClient("google", kim, request));
        assertNull(request.getSession(false));
        keys.removeAuthorizedClient("google", kim, request, response);
    }
}
