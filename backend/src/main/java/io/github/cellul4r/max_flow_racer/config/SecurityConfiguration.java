package io.github.cellul4r.max_flow_racer.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.LogoutConfigurer;
import org.springframework.security.web.SecurityFilterChain;

/**
 * The guard in front of every controller (HOST-AUTH). Until HA-3 it lets every
 * request through, with or without a login, so the controllers still decide
 * themselves who may do what.
 */
@Configuration
public class SecurityConfiguration {

    /**
     * CSRF tokens come with SEC-1: until then the check would refuse every
     * POST, also the players' joins. Spring's own logout page is off because
     * logging out gets a URL of its own (HA-2c).
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) {
        return http
                .authorizeHttpRequests(urls -> urls.anyRequest().permitAll())
                .csrf(CsrfConfigurer::disable)
                .logout(LogoutConfigurer::disable)
                .build();
    }
}
