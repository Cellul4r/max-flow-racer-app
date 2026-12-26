package io.github.cellul4r.max_flow_racer.account.framework.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.session.web.http.CookieSerializer;

import io.github.cellul4r.max_flow_racer.account.infrastructure.security.SignedCookieSerializer;

/** Reads the real settings files, so it shows what a server does with and without LOGIN_COOKIE_SECRET. */
class LoginCookieConfigurationTest {
    private static final String NO_SECRET = "LOGIN_COOKIE_SECRET=";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(LoginCookieConfiguration.class);

    @Test
    void theLoginCookieIsSigned() {
        runner.withPropertyValues("LOGIN_COOKIE_SECRET=a-secret-with-32-characters-0001").run(context ->
                assertThat(context.getBean(CookieSerializer.class)).isInstanceOf(SignedCookieSerializer.class));
    }

    /** So nobody can forget it in production. */
    @Test
    void theServerDoesNotStartWithoutASecret() {
        runner.withPropertyValues(NO_SECRET).run(context -> assertThat(context).getFailure()
                .rootCause().hasMessageContaining("Set LOGIN_COOKIE_SECRET"));
    }

    /** A new developer sets nothing up, and no secret is committed (NFR-024). A restart then ends the logins. */
    @ParameterizedTest
    @ValueSource(strings = {"dev", "openapi", "test"})
    void aServerThatIsNotForRealUsersMakesUpASecret(String profile) {
        runner.withPropertyValues("spring.profiles.active=" + profile)
                .run(context -> assertThat(context).hasNotFailed());
    }

    /** With their own secret, a developer stays logged in after a restart. */
    @Test
    void aDeveloperCanSetTheirOwnSecret() {
        runner.withPropertyValues("spring.profiles.active=dev", "LOGIN_COOKIE_SECRET=short")
                .run(context -> assertThat(context).hasFailed());
    }
}
