package io.github.cellul4r.max_flow_racer.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.LogoutConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfFilter;

import io.github.cellul4r.max_flow_racer.account.application.PrepareDevelopmentHostUseCase;
import io.github.cellul4r.max_flow_racer.account.presentation.GoogleLogin;
import io.github.cellul4r.max_flow_racer.config.limits.RequestLimits;
import io.github.cellul4r.max_flow_racer.shared.presentation.DevelopmentHost;
import jakarta.servlet.DispatcherType;
import tools.jackson.databind.json.JsonMapper;

/**
 * The guard in front of every controller (HOST-AUTH). A URL asks for a login
 * unless it is listed here as open, so one that somebody adds and forgets is
 * closed. Whose game it is stays the use cases' question.
 */
@Configuration
public class SecurityConfiguration {
    /** Becoming someone who is logged in. */
    private static final String[] LOGGING_IN = {"/api/accounts", "/api/login", "/api/logout"};
    /** Whether the login page shows "Log in with Google". That login itself is answered before this list. */
    private static final String LOGIN_METHODS = "/api/login/methods";
    /** What people do after opening a link in an email, or to get one. The secret in the link is the proof. */
    private static final String[] LINKS_IN_EMAILS = {"/api/forgot-password", "/api/new-password",
            "/api/confirm-email"};
    /** The playground makes networks without an account. */
    private static final String PLAYGROUND = "/api/problem-previews";
    /** Players have a seat cookie and never an account. */
    private static final String[] PLAYERS = {"/api/join-codes/**", "/api/seats/**"};
    /** Host and players use the same address, and connecting to it asks who they are. */
    private static final String LIVE_UPDATES = "/api/live";
    /** For whoever runs the server, and the API documentation where a profile switches it on. */
    private static final String[] OPERATIONS = {"/actuator/health/**", "/v3/api-docs/**", "/v3/api-docs.yaml",
            "/swagger-ui.html", "/swagger-ui/**"};

    /**
     * An error keeps its own answer: the server handles some of them by asking
     * for its error page, which passes the guard once more.
     *
     * Spring's own check against other websites (CSRF) is off because it needs
     * a token that every page has to fetch first. {@link OtherWebsitesFilter}
     * stands in its place and asks the browser instead (SEC-1). Spring's own
     * logout page is off because logging out has a URL of its own. So is the
     * memory of the page that a refused visitor wanted, which would save a
     * session for each of them.
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationEntryPoint notLoggedIn,
            DevelopmentHost developmentHost, PrepareDevelopmentHostUseCase prepareHost, GoogleLogin googleLogin,
            JsonMapper json, RequestLimits limits) {
        googleLogin.addTo(http);
        limits.addTo(http);
        return http
                .authorizeHttpRequests(urls -> urls
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, LOGGING_IN).permitAll()
                        .requestMatchers(HttpMethod.GET, LOGIN_METHODS).permitAll()
                        .requestMatchers(HttpMethod.POST, LINKS_IN_EMAILS).permitAll()
                        .requestMatchers(HttpMethod.POST, PLAYGROUND).permitAll()
                        .requestMatchers(PLAYERS).permitAll()
                        .requestMatchers(LIVE_UPDATES).permitAll()
                        .requestMatchers(OPERATIONS).permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(new OtherWebsitesFilter(json), CsrfFilter.class)
                .addFilterBefore(new DevelopmentHostFilter(developmentHost, prepareHost),
                        AnonymousAuthenticationFilter.class)
                .exceptionHandling(refusals -> refusals.authenticationEntryPoint(notLoggedIn))
                .requestCache(RequestCacheConfigurer::disable)
                .csrf(CsrfConfigurer::disable)
                .logout(LogoutConfigurer::disable)
                .build();
    }

    @Bean
    DevelopmentHost developmentHost(
            @Value("${max-flow-racer.development-host.enabled:false}") boolean enabled) {
        return new DevelopmentHost(enabled);
    }
}
