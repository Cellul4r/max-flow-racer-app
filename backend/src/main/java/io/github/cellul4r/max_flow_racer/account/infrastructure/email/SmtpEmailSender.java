package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import java.nio.charset.StandardCharsets;

import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import io.github.cellul4r.max_flow_racer.account.domain.Email;

/** Hands emails to an outside email service over SMTP, the language that all of them speak. */
public final class SmtpEmailSender implements EmailSender {
    private static final String SENDER_NAME = "MaxFlow Racer";

    private final JavaMailSender service;
    private final Email from;

    public SmtpEmailSender(JavaMailSender service, Email from) {
        if (service == null || from == null) {
            throw new IllegalArgumentException("Sending emails needs an email service and a sender");
        }
        this.service = service;
        this.from = from;
    }

    @Override
    public void send(EmailMessage message) {
        service.send(mime -> {
            var email = new MimeMessageHelper(mime, StandardCharsets.UTF_8.name());
            email.setFrom(from.value(), SENDER_NAME);
            email.setTo(message.to().value());
            email.setSubject(message.subject());
            email.setText(message.text());
        });
    }
}
