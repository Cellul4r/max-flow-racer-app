package io.github.cellul4r.max_flow_racer.account.framework.config;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.oidc.authentication.OidcAuthorizationCodeAuthenticationProvider;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.converter.ClaimTypeConverter;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import io.github.cellul4r.max_flow_racer.account.application.LogInWithGoogleUseCase;
import io.github.cellul4r.max_flow_racer.account.infrastructure.email.SiteAddress;
import io.github.cellul4r.max_flow_racer.account.presentation.BackFromGoogle;
import io.github.cellul4r.max_flow_racer.account.presentation.ForgottenGoogleKeys;
import io.github.cellul4r.max_flow_racer.account.presentation.GoogleLogin;
import io.github.cellul4r.max_flow_racer.account.presentation.GoogleLoginAttempts;
import io.github.cellul4r.max_flow_racer.account.presentation.GoogleLoginStart;
import io.github.cellul4r.max_flow_racer.account.presentation.LoginSession;

/**
 * Logging in with Google (HOST-AUTH HA-5), when the server has settings for
 * it. Spring Security goes to Google, swaps the code for the signed note about
 * the person, and checks it.
 *
 * <p>Its two filters are put together here instead of with
 * {@code oauth2Login()}, because that makes them remember Google's answer as
 * the login. Google's number of a person looks like our number of an account,
 * so only {@link LoginSession} may decide who is logged in.
 */
@Configuration
public class GoogleLoginConfiguration {
    private static final Logger LOG = LoggerFactory.getLogger(GoogleLoginConfiguration.class);

    /** For each of two questions, so a person waits 10 seconds at most when Google doesn't answer. */
    private static final Duration LONGEST_CONNECTING = Duration.ofSeconds(2);
    private static final Duration LONGEST_WAITING = Duration.ofSeconds(3);

    /** Google's own addresses, as Spring Security knows them. Tests put a pretend Google in their place. */
    @Bean
    public ClientRegistration.Builder googleAddresses() {
        return CommonOAuth2Provider.GOOGLE.getBuilder(GoogleLoginStart.GOOGLE);
    }

    @Bean
    public GoogleLogin googleLogin(ClientRegistration.Builder addresses,
            @Value("${max-flow-racer.google-login.client-id}") String id,
            @Value("${max-flow-racer.google-login.client-secret}") String secret,
            @Value("${max-flow-racer.site-url}") String siteUrl, LogInWithGoogleUseCase logIn,
            LoginSession loginSession) {
        if (!StringUtils.hasText(id) && !StringUtils.hasText(secret)) {
            LOG.info("Logging in with Google is off. docs/backend/google-login.md says how to turn it on.");
            return GoogleLogin.off();
        }
        requireBoth(id, secret);
        String site = new SiteAddress(siteUrl).value();
        ClientRegistration google = addresses.clientId(id).clientSecret(secret)
                .redirectUri(site + GoogleLoginStart.BACK_PATH)
                .scope(OidcScopes.OPENID, OidcScopes.EMAIL).build();
        var clients = new InMemoryClientRegistrationRepository(google);
        var attempts = new GoogleLoginAttempts();

        var toGoogle = new OAuth2AuthorizationRequestRedirectFilter(new GoogleLoginStart(clients));
        toGoogle.setAuthorizationRequestRepository(attempts);

        var whatNext = new BackFromGoogle(logIn, loginSession, site);
        var backFromGoogle = new OAuth2LoginAuthenticationFilter(clients, new ForgottenGoogleKeys(),
                GoogleLoginStart.BACK_PATH);
        backFromGoogle.setRequiresAuthenticationRequestMatcher(PathPatternRequestMatcher.withDefaults()
                .matcher(HttpMethod.GET, GoogleLoginStart.BACK_PATH));
        backFromGoogle.setAuthorizationRequestRepository(attempts);
        backFromGoogle.setAuthenticationManager(new ProviderManager(noteChecker(google)));
        backFromGoogle.setAuthenticationSuccessHandler(whatNext);
        backFromGoogle.setAuthenticationFailureHandler(whatNext);
        return GoogleLogin.with(toGoogle, backFromGoogle);
    }

    /** Half of the settings is a mistake, and otherwise only the first person who clicks the button would see it. */
    private static void requireBoth(String id, String secret) {
        if (!StringUtils.hasText(id) || !StringUtils.hasText(secret)) {
            String missing = StringUtils.hasText(id) ? "GOOGLE_CLIENT_SECRET" : "GOOGLE_CLIENT_ID";
            throw new IllegalArgumentException("Set " + missing + " too, or neither of the two, so logging in with "
                    + "Google is off (docs/backend/google-login.md)");
        }
    }

    /** Swaps the code for the note and checks it. The note has all we need, so Google isn't asked a third time. */
    private static OidcAuthorizationCodeAuthenticationProvider noteChecker(ClientRegistration google) {
        var onlyTheNote = new OidcUserService();
        onlyTheNote.setRetrieveUserInfo(person -> false);
        var checker = new OidcAuthorizationCodeAuthenticationProvider(codeSwapper(), onlyTheNote);
        JwtDecoder reader = noteReader(google);
        checker.setJwtDecoderFactory(client -> reader);
        return checker;
    }

    /** As Spring Security makes it, but with an end to the waiting. */
    private static RestClientAuthorizationCodeTokenResponseClient codeSwapper() {
        var swapper = new RestClientAuthorizationCodeTokenResponseClient();
        swapper.setRestClient(RestClient.builder().requestFactory(withinSeconds())
                .configureMessageConverters(converters -> converters.disableDefaults()
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler()).build());
        return swapper;
    }

    /** As Spring Security makes it, but with an end to the waiting. It remembers Google's keys for a while. */
    private static JwtDecoder noteReader(ClientRegistration google) {
        NimbusJwtDecoder reader = NimbusJwtDecoder.withJwkSetUri(google.getProviderDetails().getJwkSetUri())
                .jwsAlgorithm(SignatureAlgorithm.RS256).restOperations(new RestTemplate(withinSeconds())).build();
        reader.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                List.of(new JwtTimestampValidator(), new OidcIdTokenValidator(google))));
        reader.setClaimSetConverter(
                new ClaimTypeConverter(OidcIdTokenDecoderFactory.createDefaultClaimTypeConverters()));
        return reader;
    }

    private static SimpleClientHttpRequestFactory withinSeconds() {
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(LONGEST_CONNECTING);
        requests.setReadTimeout(LONGEST_WAITING);
        return requests;
    }
}
