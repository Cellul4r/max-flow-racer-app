package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyConfirmedException;
import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyUsedException;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidEmailException;
import io.github.cellul4r.max_flow_racer.account.application.error.LinkNotWorkingException;
import io.github.cellul4r.max_flow_racer.account.application.error.TooManyEmailsException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongCurrentPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.support.LinkFixtures;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;

/** Ann mistyped her email when she registered, so no link ever reaches her (HOST-AUTH HA-6). */
class CorrectEmailUseCaseTest {
    private static final String RIGHT = "ann@right-school.com";

    private final LinkFixtures given = new LinkFixtures();
    private final EmailLinks links = new EmailLinks(given.links, given.random, given.clock);
    private final ConfirmEmailUseCase confirm = new ConfirmEmailUseCase(given.links, given.clock);
    private final CorrectEmailUseCase correct = new CorrectEmailUseCase(
            given.hasher, given.links, given.random, given.clock, given.background, given.emails);

    @Test
    void theRightEmailGetsALinkAndTheOldLinkIsWorthless() {
        String oldLink = links.create(given.ann, LinkPurpose.CONFIRM_EMAIL).orElseThrow().value();

        Account corrected = correct.execute(given.ann.id(), " Ann@Right-School.com", "blue-river7");
        assertEquals(RIGHT, corrected.email().value());
        assertEquals("blue-river7", given.passwordOf(RIGHT));
        assertEquals(List.of(), given.emails.sent());
        given.background.doAll();

        assertEquals(List.of("confirm: " + RIGHT), given.emails.sent());
        assertThrows(LinkNotWorkingException.class, () -> confirm.execute(oldLink));
        confirm.execute(given.emails.lastLink());
        assertTrue(given.isConfirmed(given.ann));
    }

    /** Whoever sits down at an open computer could otherwise send the next password link to themselves. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "blue-river8", "short"})
    void aWrongPasswordChangesNothing(String typed) {
        refuses(WrongCurrentPasswordException.class, given.ann.id(), RIGHT, typed);
    }

    @Test
    void somethingThatIsNoEmailChangesNothing() {
        refuses(InvalidEmailException.class, given.ann.id(), "ann@right", "blue-river7");
    }

    @Test
    void anEmailThatHasAnAccountChangesNothing() {
        refuses(EmailAlreadyUsedException.class, given.ann.id(), "ben@school.com", "blue-river7");
    }

    @Test
    void afterThreeLinksInAnHourNothingChanges() {
        for (int i = 0; i < 3; i++) {
            links.create(given.ann, LinkPurpose.CONFIRM_EMAIL);
        }

        refuses(TooManyEmailsException.class, given.ann.id(), RIGHT, "blue-river7");
    }

    /** It is proven to be the owner's, and "Forgot password?" sends its links there. */
    @Test
    void aConfirmedEmailStays() {
        confirm.execute(links.create(given.ann, LinkPurpose.CONFIRM_EMAIL).orElseThrow().value());

        refuses(EmailAlreadyConfirmedException.class, given.ann.id(), RIGHT, "blue-river7");
        assertEquals(List.of(), given.hasher.hashed());
    }

    @Test
    void anAccountWithoutAPasswordHasNoneToType() {
        refuses(WrongCurrentPasswordException.class, 99, RIGHT, "blue-river7");
    }

    @Test
    void needsAllItsParts() {
        assertThrows(IllegalArgumentException.class, () -> new CorrectEmailUseCase(
                null, given.links, given.random, given.clock, given.background, given.emails));
        assertThrows(IllegalArgumentException.class, () -> new CorrectEmailUseCase(
                given.hasher, null, given.random, given.clock, given.background, given.emails));
        assertThrows(IllegalArgumentException.class, () -> new CorrectEmailUseCase(
                given.hasher, given.links, null, given.clock, given.background, given.emails));
        assertThrows(IllegalArgumentException.class, () -> new CorrectEmailUseCase(
                given.hasher, given.links, given.random, null, given.background, given.emails));
        assertThrows(IllegalArgumentException.class, () -> new CorrectEmailUseCase(
                given.hasher, given.links, given.random, given.clock, null, given.emails));
        assertThrows(IllegalArgumentException.class, () -> new CorrectEmailUseCase(
                given.hasher, given.links, given.random, given.clock, given.background, null));
    }

    private void refuses(Class<? extends RuntimeException> refusal, long accountId, String email, String password) {
        assertThrows(refusal, () -> correct.execute(accountId, email, password));
        given.background.doAll();

        assertEquals(given.ann.email(), given.accounts.findById(given.ann.id()).orElseThrow().email());
        assertFalse(given.accounts.hashesByEmail().containsKey(RIGHT));
        assertEquals(List.of(), given.emails.sent());
    }
}
