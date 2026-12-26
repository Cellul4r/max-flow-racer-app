package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;

/** The words of each email. */
class AccountEmailsTest {
    private static final Email ANN = Email.of("ann@school.com");
    private static final LinkToken LINK = new LinkToken("AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8");
    private static final SiteAddress SITE = new SiteAddress("https://maxflow.example");

    private final List<EmailMessage> sent = new ArrayList<>();
    private final AccountEmails emails = new AccountEmails(sent::add, SITE);

    @Test
    void afterAChangedPassword() {
        emails.passwordChanged(ANN);

        assertEquals(List.of(new EmailMessage("password-changed email", ANN,
                "Your MaxFlow Racer password was changed", """
                Hi,

                The password of your MaxFlow Racer account was just changed, and every other device was logged out.

                If it was you, there is nothing to do.

                If it wasn't you, choose a new password here:
                https://maxflow.example/forgot-password
                """)), sent);
    }

    @Test
    void afterForgettingThePassword() {
        emails.chooseNewPassword(ANN, LINK);

        assertEquals(List.of(new EmailMessage("new-password email", ANN, "Choose a new MaxFlow Racer password", """
                Hi,

                Someone asked for a new password for your MaxFlow Racer account.

                If it was you, open this link:
                https://maxflow.example/new-password#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8

                It works once, for 1 hour.

                If it wasn't you, you can ignore this email. Nothing changes.
                """)), sent);
    }

    @Test
    void afterRegistering() {
        emails.confirmEmail(ANN, LINK);

        assertEquals(List.of(new EmailMessage("confirmation email", ANN,
                "Please confirm your email for MaxFlow Racer", """
                Hi,

                Welcome to MaxFlow Racer! Please confirm that this is your email:
                https://maxflow.example/confirm-email#AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8

                The link works for 24 hours. You can already make and host games before that.

                If you didn't register, you can ignore this email.
                """)), sent);
    }

    @Test
    void afterAddingGoogleToAnAccountWithAPassword() {
        emails.googleLoginAdded(ANN);

        assertEquals(List.of(new EmailMessage("Google-login-added email", ANN,
                "You can now log in to MaxFlow Racer with Google", """
                Hi,

                Google login was just added to your MaxFlow Racer account. Your password still works too.

                If it was you, there is nothing to do.

                If it wasn't you, someone can use your Google account, so please change your Google password first.
                """)), sent);
    }

    @Test
    void afterRemovingAPasswordThatSomebodyElseMayHaveChosen() {
        emails.passwordRemoved(ANN);

        assertEquals(List.of(new EmailMessage("password-removed email", ANN,
                "Your MaxFlow Racer password was removed", """
                Hi,

                You just logged in to MaxFlow Racer with Google.

                Your account also had a password, but its email was never confirmed, so somebody else could have
                chosen it. We removed it and logged out every other device. Your games are still there.

                If you want a password too, choose one here:
                https://maxflow.example/forgot-password
                """)), sent);
    }

    /** Spring writes an object to the log when debug logging is on. */
    @Test
    void aMessageNeverShowsItsReceiverOrText() {
        emails.passwordChanged(ANN);

        assertFalse(sent.getFirst().toString().contains("ann@school.com"));
        assertFalse(sent.getFirst().toString().contains("Hi"));
    }

    @Test
    void needsASenderAndTheSite() {
        assertThrows(IllegalArgumentException.class, () -> new AccountEmails(null, SITE));
        assertThrows(IllegalArgumentException.class, () -> new AccountEmails(sent::add, null));
    }
}
