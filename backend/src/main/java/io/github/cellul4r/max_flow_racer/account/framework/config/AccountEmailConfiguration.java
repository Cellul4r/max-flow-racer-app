package io.github.cellul4r.max_flow_racer.account.framework.config;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.util.StringUtils;

import io.github.bucket4j.TimeMeter;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.infrastructure.background.QueuedBackgroundWork;
import io.github.cellul4r.max_flow_racer.account.infrastructure.email.AccountEmails;
import io.github.cellul4r.max_flow_racer.account.infrastructure.email.LimitedAccountEmails;
import io.github.cellul4r.max_flow_racer.account.infrastructure.email.PersistentEmailSender;
import io.github.cellul4r.max_flow_racer.account.infrastructure.email.SiteAddress;
import io.github.cellul4r.max_flow_racer.account.infrastructure.email.SmtpEmailSender;

/**
 * Sending emails (HOST-AUTH HA-6). Spring Boot makes the {@link JavaMailSender}
 * from the {@code spring.mail} settings; the server doesn't start when one of
 * them is missing, so nobody finds out from an email that never comes.
 */
@Configuration
public class AccountEmailConfiguration {
    /** One slow email leaves the other free, and both together use at most two database connections. */
    private static final int THREADS = 2;
    private static final int MOST_WAITING = 100;
    /** Docker and Azure end a server that needs more than 30 seconds to stop. */
    private static final Duration LONGEST_STOP = Duration.ofSeconds(20);
    private static final Duration PAUSE_BEFORE_TRYING_AGAIN = Duration.ofSeconds(1);

    @Bean
    public BackgroundWork backgroundWork() {
        return new QueuedBackgroundWork(THREADS, MOST_WAITING, LONGEST_STOP);
    }

    @Bean
    public AccountEmailsGateway accountEmails(JavaMailSender service, MailProperties settings,
            @Value("${max-flow-racer.email.from}") String from, @Value("${max-flow-racer.site-url}") String siteUrl,
            @Value("${max-flow-racer.limits.enabled}") boolean limited,
            @Value("${max-flow-racer.email.most-per-hour}") int mostPerHour) {
        requireAll(settings, from, siteUrl);
        var smtp = new SmtpEmailSender(service, sender(from));
        var emails = new AccountEmails(new PersistentEmailSender(smtp, PAUSE_BEFORE_TRYING_AGAIN),
                new SiteAddress(siteUrl));
        return limited ? new LimitedAccountEmails(emails, mostPerHour, TimeMeter.SYSTEM_NANOTIME) : emails;
    }

    private static void requireAll(MailProperties settings, String from, String siteUrl) {
        Map<String, String> required = new LinkedHashMap<>();
        required.put("MAIL_HOST", settings.getHost());
        required.put("MAIL_USERNAME", settings.getUsername());
        required.put("MAIL_PASSWORD", settings.getPassword());
        required.put("MAIL_FROM", from);
        required.put("SITE_URL", siteUrl);
        String missing = required.entrySet().stream().filter(setting -> !StringUtils.hasText(setting.getValue()))
                .map(Map.Entry::getKey).collect(Collectors.joining(", "));
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Set " + missing
                    + " so the server can send emails (docs/backend/emails.md)");
        }
    }

    private static Email sender(String from) {
        if (Email.validate(from).isPresent()) {
            throw new IllegalArgumentException("Set MAIL_FROM to an email address, like no-reply@example.com");
        }
        return Email.of(from);
    }
}
