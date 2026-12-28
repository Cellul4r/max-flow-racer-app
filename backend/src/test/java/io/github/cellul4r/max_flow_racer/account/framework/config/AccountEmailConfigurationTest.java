package io.github.cellul4r.max_flow_racer.account.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.health.autoconfigure.contributor.HealthContributorAutoConfiguration;
import org.springframework.boot.mail.autoconfigure.MailHealthContributorAutoConfiguration;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.mail.health.MailHealthIndicator;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;
import io.github.cellul4r.max_flow_racer.support.TestInbox;
import io.github.cellul4r.max_flow_racer.support.TestInbox.ReceivedEmail;

/** Reads the real settings files and talks to a real email service, so it shows what a server does with them. */
@ExtendWith(OutputCaptureExtension.class)
class AccountEmailConfigurationTest {
    private static final TestInbox INBOX = TestInbox.shared();

    private final Email ann = Email.of("ann-" + UUID.randomUUID() + "@school.com");
    private final ApplicationContextRunner anyServer = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class,
                    MailHealthContributorAutoConfiguration.class, HealthContributorAutoConfiguration.class))
            .withUserConfiguration(AccountEmailConfiguration.class);
    private final ApplicationContextRunner realServer = anyServer.withPropertyValues(
            "MAIL_HOST=" + INBOX.host(), "MAIL_PORT=" + INBOX.port(), "MAIL_USERNAME=racer", "MAIL_PASSWORD=secret",
            "MAIL_FROM=no-reply@maxflow.example", "SITE_URL=https://maxflow.example");
    private final ApplicationContextRunner development = anyServer.withPropertyValues(
            "spring.profiles.active=dev", "MAIL_HOST=" + INBOX.host(), "MAIL_PORT=" + INBOX.port());

    @Test
    void anEmailArrivesInTheInboxOfADeveloper() {
        development.run(context -> context.getBean(AccountEmailsGateway.class).passwordChanged(ann));

        ReceivedEmail email = INBOX.await(ann.value(), "password was changed");
        assertEquals("MaxFlow Racer", email.fromName());
        assertEquals("no-reply@max-flow-racer.test", email.from());
        assertEquals(List.of(ann.value()), email.to());
        assertTrue(email.text().endsWith("choose a new password here:\nhttp://localhost:5173/forgot-password\n"),
                email.text());
        assertTrue(email.messageId().endsWith("@max-flow-racer.test"),
                "shows the name of the server's user and computer: " + email.messageId());
    }

    /** Here as with Azure's free domain, which allows 10 emails an hour (SEC-4b). */
    @Test
    void theWholeSiteSendsOnlySoManyLinks(CapturedOutput log) {
        var link = new LinkToken("AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8");
        development.withPropertyValues("MAIL_MOST_PER_HOUR=10").run(context -> {
            var emails = context.getBean(AccountEmailsGateway.class);
            emails.confirmEmail(ann, link);
            emails.confirmEmail(ann, link);
            emails.confirmEmail(ann, link);
        });

        INBOX.await(ann.value(), "confirm your email");
        assertEquals(2, INBOX.emailsTo(ann.value()).size());
        assertTrue(log.getOut().contains("Not sent: confirmation email (too many in the last hour)"), log.getOut());
    }

    /** Without encryption, everyone between the server and the email service could read a secret link. */
    @Test
    void aRealServerRefusesAnEmailServiceWithoutEncryption(CapturedOutput log) {
        realServer.run(context -> {
            assertThat(context).hasNotFailed();
            context.getBean(AccountEmailsGateway.class).passwordChanged(ann);
        });

        assertTrue(log.getOut().contains("Not sent"), log.getOut());
        assertEquals(List.of(), INBOX.emailsTo(ann.value()));
    }

    /** So nobody can forget one in production. */
    @ParameterizedTest
    @ValueSource(strings = {"MAIL_HOST", "MAIL_USERNAME", "MAIL_PASSWORD", "MAIL_FROM", "SITE_URL"})
    void aRealServerDoesNotStartWithoutItsSettingsAndNamesTheMissingOne(String setting) {
        realServer.withPropertyValues(setting + "=").run(context -> assertThat(context).getFailure()
                .rootCause().hasMessageContaining("Set " + setting));
    }

    @Test
    void itNamesAllMissingSettingsAtOnce() {
        anyServer.withPropertyValues("MAIL_HOST=", "MAIL_USERNAME=", "MAIL_PASSWORD=", "MAIL_FROM=", "SITE_URL=")
                .run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining(
                        "Set MAIL_HOST, MAIL_USERNAME, MAIL_PASSWORD, MAIL_FROM, SITE_URL"));
    }

    @ParameterizedTest
    @CsvSource({"MAIL_FROM=MaxFlow Racer, MAIL_FROM", "SITE_URL=http://maxflow.example, SITE_URL"})
    void aSettingThatCannotWorkIsNamedToo(String wrong, String setting) {
        realServer.withPropertyValues(wrong).run(context -> assertThat(context).getFailure()
                .rootCause().hasMessageContaining(setting));
    }

    /** A new developer sets nothing up. */
    @ParameterizedTest
    @ValueSource(strings = {"dev", "openapi", "test"})
    void aServerThatIsNotForRealUsersNeedsNoSettings(String profile) {
        anyServer.withPropertyValues("spring.profiles.active=" + profile)
                .run(context -> assertThat(context).hasNotFailed());
    }

    /** A thread that waits forever for the email service is lost, and there are only two. */
    @Test
    void waitingForTheEmailServiceHasAnEnd() {
        realServer.run(context -> assertThat(context
                .getBean(JavaMailSenderImpl.class).getJavaMailProperties())
                .containsEntry("mail.smtp.connectiontimeout", "5000")
                .containsEntry("mail.smtp.timeout", "10000")
                .containsEntry("mail.smtp.writetimeout", "10000"));
    }

    /** Otherwise Azure would restart a healthy server because the email service is down. */
    @Test
    void theHealthCheckDoesNotAskTheEmailService() {
        realServer.run(context -> assertThat(context).doesNotHaveBean(MailHealthIndicator.class));
    }
}
