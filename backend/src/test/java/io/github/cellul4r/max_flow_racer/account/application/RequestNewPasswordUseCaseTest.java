package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.account.application.error.InvalidEmailException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.FindAccountByEmailGateway;
import io.github.cellul4r.max_flow_racer.account.application.support.LinkFixtures;

/** "Forgot password?" (HOST-AUTH HA-6): whoever asks never learns whether the email has an account. */
class RequestNewPasswordUseCaseTest {
    private final LinkFixtures given = new LinkFixtures();
    private final EmailLinks links = new EmailLinks(given.links, given.random, given.clock);
    private final RequestNewPasswordUseCase forgot =
            new RequestNewPasswordUseCase(given.accounts, links, given.background, given.emails);

    @Test
    void theOwnerGetsALink() {
        forgot.execute(" Ann@School.com ");
        given.background.doAll();

        assertEquals(List.of("choose a new password: ann@school.com"), given.emails.sent());
    }

    /** Somebody who came with Google can choose a password too, so they get in when Google is blocked. */
    @Test
    void anAccountWithoutAPasswordGetsALinkToo() {
        given.logInWithGoogle("kim-1", "kim@school.com");

        forgot.execute("kim@school.com");
        given.background.doAll();

        assertEquals(List.of("choose a new password: kim@school.com"), given.emails.sent());
    }

    @Test
    void anEmailWithoutAnAccountGetsNothing() {
        forgot.execute("nobody@school.com");
        given.background.doAll();

        assertEquals(List.of(), given.emails.sent());
    }

    /** Looking for the account takes time, and more when there is one, so the answer must not wait for it. */
    @Test
    void theAnswerComesBeforeAnyoneLooksForTheAccount() {
        FindAccountByEmailGateway untouched = email -> {
            throw new AssertionError("looked for " + email);
        };

        new RequestNewPasswordUseCase(untouched, links, given.background, given.emails).execute("ann@school.com");
    }

    @Test
    void theFourthTimeInAnHourSendsNothingAndSaysNothing() {
        for (int i = 0; i < 4; i++) {
            forgot.execute("ann@school.com");
        }
        given.background.doAll();
        assertEquals(3, given.emails.sent().size());

        given.clock.forward(Duration.ofHours(1));
        forgot.execute("ann@school.com");
        given.background.doAll();
        assertEquals(4, given.emails.sent().size());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"ann", "ann@school"})
    void somethingThatIsNoEmailIsRefused(String typed) {
        assertThrows(InvalidEmailException.class, () -> forgot.execute(typed));
    }

    @Test
    void needsAllItsParts() {
        assertThrows(IllegalArgumentException.class,
                () -> new RequestNewPasswordUseCase(null, links, given.background, given.emails));
        assertThrows(IllegalArgumentException.class,
                () -> new RequestNewPasswordUseCase(given.accounts, null, given.background, given.emails));
        assertThrows(IllegalArgumentException.class,
                () -> new RequestNewPasswordUseCase(given.accounts, links, null, given.emails));
        assertThrows(IllegalArgumentException.class,
                () -> new RequestNewPasswordUseCase(given.accounts, links, given.background, null));
    }
}
