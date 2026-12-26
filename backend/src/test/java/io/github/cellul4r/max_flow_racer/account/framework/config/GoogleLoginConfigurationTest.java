package io.github.cellul4r.max_flow_racer.account.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import io.github.cellul4r.max_flow_racer.account.application.LogInWithGoogleUseCase;
import io.github.cellul4r.max_flow_racer.account.application.gateway.GoogleLoginGateway;
import io.github.cellul4r.max_flow_racer.account.application.support.SentEmails;
import io.github.cellul4r.max_flow_racer.account.application.support.WaitingWork;
import io.github.cellul4r.max_flow_racer.account.presentation.GoogleLogin;
import io.github.cellul4r.max_flow_racer.account.presentation.LoginSession;

/** Reads the real settings file, so it shows what a server does with and without Google's settings. */
@ExtendWith(OutputCaptureExtension.class)
class GoogleLoginConfigurationTest {
    private final ApplicationContextRunner server = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(GoogleLoginConfiguration.class)
            .withBean(LoginSession.class, () -> new LoginSession(Clock.systemUTC()))
            .withBean(LogInWithGoogleUseCase.class, () -> new LogInWithGoogleUseCase(mock(GoogleLoginGateway.class),
                    Clock.systemUTC(), new WaitingWork(), new SentEmails()))
            .withPropertyValues("SITE_URL=https://maxflow.example", "GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET=");

    /** Nobody needs an account at Google to work on the site. */
    @Test
    void withoutSettingsItIsOffAndTheLogSaysSo(CapturedOutput log) {
        server.run(context -> assertThat(context.getBean(GoogleLogin.class).isOn()).isFalse());

        assertThat(log.getAll()).contains("Logging in with Google is off");
    }

    /** Making the settings asks Google nothing, so the server also starts while Google is down. */
    @Test
    void withBothSettingsItIsOn(CapturedOutput log) {
        server.withPropertyValues("GOOGLE_CLIENT_ID=our-id", "GOOGLE_CLIENT_SECRET=our-secret")
                .run(context -> assertThat(context.getBean(GoogleLogin.class).isOn()).isTrue());

        assertThat(log.getAll()).doesNotContain("Logging in with Google is off").doesNotContain("our-secret");
    }

    /** Somebody wanted it and forgot half, which a button that never works would show only much later. */
    @ParameterizedTest
    @CsvSource({"GOOGLE_CLIENT_ID=our-id, GOOGLE_CLIENT_SECRET", "GOOGLE_CLIENT_SECRET=our-secret, GOOGLE_CLIENT_ID"})
    void withOnlyOneSettingTheServerDoesNotStartAndNamesTheOther(String given, String missing) {
        server.withPropertyValues(given).run(context -> assertThat(context).getFailure().rootCause()
                .hasMessageContaining("Set " + missing + " too").hasMessageNotContaining("our-secret"));
    }
}
