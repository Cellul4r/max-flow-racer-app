package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyConfirmedException;
import io.github.cellul4r.max_flow_racer.account.application.error.NotLoggedInException;
import io.github.cellul4r.max_flow_racer.account.application.error.TooManyEmailsException;
import io.github.cellul4r.max_flow_racer.account.application.support.LinkFixtures;

/** Someone who is logged in asks for a new link to confirm their email (HOST-AUTH HA-6). */
class SendConfirmationUseCaseTest {
    private final LinkFixtures given = new LinkFixtures();
    private final EmailLinks links = new EmailLinks(given.links, given.random, given.clock);
    private final SendConfirmationUseCase send =
            new SendConfirmationUseCase(given.accounts, links, given.background, given.emails);

    @Test
    void theLinkInTheEmailConfirmsIt() {
        send.execute(given.ann.id());
        assertEquals(List.of(), given.emails.sent());
        given.background.doAll();

        assertEquals(List.of("confirm: ann@school.com"), given.emails.sent());
        new ConfirmEmailUseCase(given.links, given.clock).execute(given.emails.lastLink());
        assertTrue(given.isConfirmed(given.ann));
    }

    /** They are logged in, so they may know, unlike someone who asks for a new password. */
    @Test
    void theFourthTimeInAnHourTheyAreTold() {
        for (int i = 0; i < 3; i++) {
            send.execute(given.ann.id());
        }

        var refused = assertThrows(TooManyEmailsException.class, () -> send.execute(given.ann.id()));

        assertEquals("We already sent you 3 emails in the last hour. Please look in your spam folder, "
                + "or try again later.", refused.getMessage());
        given.background.doAll();
        assertEquals(3, given.emails.sent().size());
    }

    @Test
    void aConfirmedEmailNeedsNoLink() {
        send.execute(given.ann.id());
        given.background.doAll();
        new ConfirmEmailUseCase(given.links, given.clock).execute(given.emails.lastLink());

        assertThrows(EmailAlreadyConfirmedException.class, () -> send.execute(given.ann.id()));
    }

    @Test
    void anAccountThatNoLongerExistsIsNoLogin() {
        assertThrows(NotLoggedInException.class, () -> send.execute(99));
    }

    @Test
    void needsAllItsParts() {
        assertThrows(IllegalArgumentException.class,
                () -> new SendConfirmationUseCase(null, links, given.background, given.emails));
        assertThrows(IllegalArgumentException.class,
                () -> new SendConfirmationUseCase(given.accounts, null, given.background, given.emails));
        assertThrows(IllegalArgumentException.class,
                () -> new SendConfirmationUseCase(given.accounts, links, null, given.emails));
        assertThrows(IllegalArgumentException.class,
                () -> new SendConfirmationUseCase(given.accounts, links, given.background, null));
    }
}
