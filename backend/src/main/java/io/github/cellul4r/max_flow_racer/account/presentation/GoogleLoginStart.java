package io.github.cellul4r.max_flow_racer.account.presentation;

import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Makes the address at Google that the browser is sent to, with a one-time
 * number that must come back with it. It answers this one URL only: Spring's
 * own pattern, a name after a slash, would also catch {@code /api/login/extend}.
 */
public final class GoogleLoginStart implements OAuth2AuthorizationRequestResolver {
    public static final String PATH = "/api/login/google";
    /** Where Google sends the browser. The same address stands in the settings at Google. */
    public static final String BACK_PATH = PATH + "/callback";
    public static final String GOOGLE = "google";

    private static final RequestMatcher START = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.GET, PATH);

    private final DefaultOAuth2AuthorizationRequestResolver addresses;

    public GoogleLoginStart(ClientRegistrationRepository clients) {
        addresses = new DefaultOAuth2AuthorizationRequestResolver(clients);
        // Google asks which account, so nobody on a shared computer comes in as the last person.
        addresses.setAuthorizationRequestCustomizer(address -> address
                .additionalParameters(parameters -> parameters.put("prompt", "select_account")));
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return START.matches(request) ? resolve(request, GOOGLE) : null;
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String client) {
        return addresses.resolve(request, client);
    }
}
