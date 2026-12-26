package io.github.cellul4r.max_flow_racer.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.LogoutConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

/**
 * The guard in front of every controller (HOST-AUTH). Only the URLs about
 * one's own account and login need a login. Until HA-3 every other request
 * goes through, with or without one, so the controllers still decide
 * themselves who may do what.
 */
@Configuration
public class SecurityConfiguration {

    /**
     * CSRF tokens come with SEC-1: until then the check would refuse every
     * POST, also the players' joins. Spring's own logout page is off because
     * logging out has a URL of its own. So is the memory of the page that a
     * refused visitor wanted, which would save a session for each of them.
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationEntryPoint notLoggedIn) {
        return http
                .authorizeHttpRequests(urls -> urls
                        .requestMatchers("/api/accounts/me/**", "/api/login/extend").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(refusals -> refusals.authenticationEntryPoint(notLoggedIn))
                .requestCache(RequestCacheConfigurer::disable)
                .csrf(CsrfConfigurer::disable)
                .logout(LogoutConfigurer::disable)
                .build();
    }
}
