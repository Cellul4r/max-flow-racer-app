package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

/** Brings an email to the email service. */
@FunctionalInterface
public interface EmailSender {
    /**
     * Returns when the email service has taken the email.
     *
     * @throws org.springframework.mail.MailException when it didn't take it
     */
    void send(EmailMessage message);
}
