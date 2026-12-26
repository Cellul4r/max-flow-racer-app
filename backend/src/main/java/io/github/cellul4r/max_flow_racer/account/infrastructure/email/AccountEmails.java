package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;

/** The words of each email about an account. */
public final class AccountEmails implements AccountEmailsGateway {
    private final EmailSender sender;
    private final SiteAddress site;

    public AccountEmails(EmailSender sender, SiteAddress site) {
        if (sender == null || site == null) {
            throw new IllegalArgumentException("Account emails need a sender and the address of the site");
        }
        this.sender = sender;
        this.site = site;
    }

    @Override
    public void passwordChanged(Email to) {
        sender.send(new EmailMessage("password-changed email", to, "Your MaxFlow Racer password was changed", """
                Hi,

                The password of your MaxFlow Racer account was just changed, and every other device was logged out.

                If it was you, there is nothing to do.

                If it wasn't you, choose a new password here:
                %s
                """.formatted(site.forgotPassword())));
    }

    @Override
    public void chooseNewPassword(Email to, LinkToken link) {
        sender.send(new EmailMessage("new-password email", to, "Choose a new MaxFlow Racer password", """
                Hi,

                Someone asked for a new password for your MaxFlow Racer account.

                If it was you, open this link:
                %s

                It works once, for 1 hour.

                If it wasn't you, you can ignore this email. Your password stays the same.
                """.formatted(site.newPassword(link))));
    }

    @Override
    public void confirmEmail(Email to, LinkToken link) {
        sender.send(new EmailMessage("confirmation email", to, "Please confirm your email for MaxFlow Racer", """
                Hi,

                Welcome to MaxFlow Racer! Please confirm that this is your email:
                %s

                The link works for 24 hours. You can already make and host games before that.

                If you didn't register, you can ignore this email.
                """.formatted(site.confirmEmail(link))));
    }
}
