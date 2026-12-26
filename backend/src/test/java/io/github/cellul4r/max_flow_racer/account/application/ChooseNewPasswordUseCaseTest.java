package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.account.application.error.InvalidNewPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.LinkNotWorkingException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.application.support.LinkFixtures;
import io.github.cellul4r.max_flow_racer.account.domain.LinkPurpose;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** Choosing a new password with the link from the email (HOST-AUTH HA-6). Ann has one. */
class ChooseNewPasswordUseCaseTest {
    private final LinkFixtures given = new LinkFixtures();
    private final EmailLinks links = new EmailLinks(given.links, given.random, given.clock);
    private final ChooseNewPasswordUseCase choose = new ChooseNewPasswordUseCase(
            given.hasher, given.links, given.clock, given.background, given.emails);
    private String link;

    @BeforeEach
    void annHasALink() {
        link = links.create(given.ann, LinkPurpose.NEW_PASSWORD).orElseThrow().value();
    }

    /** Whoever used the old password is out, and only the owner could open the link. */
    @Test
    void theLinkChangesThePasswordEndsEveryLoginAndConfirmsTheEmail() {
        choose.execute(link, "green-lake8");

        assertEquals("green-lake8", given.passwordOf("ann@school.com"));
        assertEquals(List.of(given.ann.id()), given.accounts.loginsEnded());
        assertTrue(given.isConfirmed(given.ann));
        assertEquals("blue-river7", given.passwordOf("ben@school.com"));
        assertFalse(given.isConfirmed(given.ben));
    }

    @Test
    void theOwnerGetsAnEmailAboutTheChangeAfterTheAnswer() {
        choose.execute(link, "green-lake8");
        assertEquals(List.of(), given.emails.sent());

        given.background.doAll();

        assertEquals(List.of("password changed: ann@school.com"), given.emails.sent());
    }

    @Test
    void theLinkWorksOnce() {
        choose.execute(link, "green-lake8");

        assertThrows(LinkNotWorkingException.class, () -> choose.execute(link, "red-hill9"));
        assertEquals("green-lake8", given.passwordOf("ann@school.com"));
    }

    /** Hashing needs a lot of memory, so made-up links must not cost any. */
    @Test
    void anOldLinkIsRefusedBeforeTheSlowHashing() {
        given.clock.forward(Duration.ofHours(1));

        refuses(link);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"abc", "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"})
    void aMadeUpLinkIsRefusedBeforeTheSlowHashing(String madeUp) {
        refuses(madeUp);
    }

    @Test
    void aConfirmationLinkIsNoPasswordLink() {
        refuses(links.create(given.ann, LinkPurpose.CONFIRM_EMAIL).map(LinkToken::value).orElseThrow());
    }

    /** They can correct it and send it again, without a new email. */
    @Test
    void aPasswordThatBreaksARuleKeepsTheLinkUsable() {
        assertThrows(InvalidNewPasswordException.class, () -> choose.execute(link, "short"));

        choose.execute(link, "green-lake8");

        assertEquals("green-lake8", given.passwordOf("ann@school.com"));
    }

    /** Nobody should think up a password first and then read that the link is too old. */
    @Test
    void anOldLinkIsNamedBeforeAWeakPassword() {
        assertThrows(LinkNotWorkingException.class, () -> choose.execute("abc", "short"));
    }

    /** Hashing is slow, so the link can be used in another window at the same moment. */
    @Test
    void whenTheLinkIsUsedDuringTheHashingItIsRefused() {
        var slowHasher = new PasswordHasher() {
            @Override
            public PasswordHash hash(Password password) {
                choose.execute(link, "red-hill9");
                given.background.doAll();
                return given.hasher.hash(password);
            }

            @Override
            public boolean matches(Password password, PasswordHash hash) {
                return given.hasher.matches(password, hash);
            }
        };

        assertThrows(LinkNotWorkingException.class, () -> new ChooseNewPasswordUseCase(
                slowHasher, given.links, given.clock, given.background, given.emails).execute(link, "green-lake8"));

        given.background.doAll();
        assertEquals("red-hill9", given.passwordOf("ann@school.com"));
        assertEquals(1, given.emails.sent().size());
    }

    @Test
    void needsAllItsParts() {
        assertThrows(IllegalArgumentException.class, () -> new ChooseNewPasswordUseCase(
                null, given.links, given.clock, given.background, given.emails));
        assertThrows(IllegalArgumentException.class, () -> new ChooseNewPasswordUseCase(
                given.hasher, null, given.clock, given.background, given.emails));
        assertThrows(IllegalArgumentException.class, () -> new ChooseNewPasswordUseCase(
                given.hasher, given.links, null, given.background, given.emails));
        assertThrows(IllegalArgumentException.class, () -> new ChooseNewPasswordUseCase(
                given.hasher, given.links, given.clock, null, given.emails));
        assertThrows(IllegalArgumentException.class, () -> new ChooseNewPasswordUseCase(
                given.hasher, given.links, given.clock, given.background, null));
    }

    private void refuses(String wrong) {
        assertThrows(LinkNotWorkingException.class, () -> choose.execute(wrong, "green-lake8"));
        given.background.doAll();

        assertEquals("blue-river7", given.passwordOf("ann@school.com"));
        assertEquals(List.of(), given.hasher.hashed());
        assertEquals(List.of(), given.emails.sent());
    }
}
