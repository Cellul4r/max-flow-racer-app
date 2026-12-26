package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.account.application.error.GoogleEmailNotConfirmedException;
import io.github.cellul4r.max_flow_racer.account.application.error.GoogleLoginRefusedException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.GoogleLoginGateway;
import io.github.cellul4r.max_flow_racer.account.application.support.InMemoryGoogleLogins;
import io.github.cellul4r.max_flow_racer.account.application.support.LinkFixtures;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AddedGoogleLogin;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.GoogleIdentity;

/** Which account a person at Google opens (HOST-AUTH HA-5). Ann and Ben already have accounts with a password. */
class LogInWithGoogleUseCaseTest {
    private static final GoogleIdentity ANN_AT_GOOGLE = person("ann-1", "ann@school.com");
    private static final GoogleIdentity KIM = person("kim-1", "kim@school.com");

    private final LinkFixtures given = new LinkFixtures();
    private final InMemoryGoogleLogins logins = given.googleLogins;
    private final LogInWithGoogleUseCase logIn =
            new LogInWithGoogleUseCase(logins, given.clock, given.background, given.emails);

    @Test
    void theFirstTimeMakesAnAccountWithAConfirmedEmailAndNoPassword() {
        Account kim = logIn.execute(KIM);

        assertEquals(new Account(3, Email.of("kim@school.com"), LinkFixtures.TEN, true), kim);
        assertEquals(Optional.of(kim), given.accounts.findById(3));
        assertFalse(given.accounts.hashesByEmail().containsKey("kim@school.com"));
        assertNoEmails();
    }

    @Test
    void theNextTimeFindsTheSameAccount() {
        Account kim = logIn.execute(KIM);

        assertEquals(kim, logIn.execute(KIM));
    }

    /** An email can change or go to somebody else, so only Google's number says who it is. */
    @Test
    void anEmailThatChangedAtGoogleStillFindsTheSameAccount() {
        Account kim = logIn.execute(KIM);

        assertEquals(kim, logIn.execute(person("kim-1", "kim.smith@school.com")));
        assertEquals(kim, logIn.execute(person("kim-1", "ben@school.com")));
        assertEquals(kim, logIn.execute(new GoogleIdentity("kim-1", Email.of("kim@school.com"), false, false)));
    }

    @Test
    void aConfirmedAccountKeepsItsPasswordAndItsOwnerIsTold() {
        given.accounts.confirmEmailOf(given.ann);

        Account account = logIn.execute(ANN_AT_GOOGLE);

        assertEquals(given.ann.id(), account.id());
        assertEquals("blue-river7", given.passwordOf("ann@school.com"));
        assertEquals(List.of(), given.accounts.loginsEnded());
        assertEquals(List.of("Google login added: ann@school.com"), emails());
    }

    /** Somebody else may have registered with the address first and be waiting for its owner. */
    @Test
    void anUnconfirmedAccountLosesItsPasswordAndItsLogins() {
        Account account = logIn.execute(ANN_AT_GOOGLE);

        assertEquals(new Account(given.ann.id(), Email.of("ann@school.com"), LinkFixtures.TEN, true), account);
        assertFalse(given.accounts.hashesByEmail().containsKey("ann@school.com"));
        assertEquals(List.of(given.ann.id()), given.accounts.loginsEnded());
        assertEquals("blue-river7", given.passwordOf("ben@school.com"));
        assertEquals(List.of("password removed: ann@school.com"), emails());
    }

    @Test
    void theOwnerIsToldOnlyOnce() {
        logIn.execute(ANN_AT_GOOGLE);
        logIn.execute(ANN_AT_GOOGLE);

        assertEquals(List.of("password removed: ann@school.com"), emails());
    }

    /** Google checked such an address once. Its owner today may be the one with the password. */
    @Test
    void anAddressGoogleDoesNotVouchForOpensNoExistingAccount() {
        given.accounts.confirmEmailOf(given.ann);
        var oldOwner = new GoogleIdentity("old-1", Email.of("ann@school.com"), true, false);

        var refusal = assertThrows(GoogleLoginRefusedException.class, () -> logIn.execute(oldOwner));

        assertEquals("This email already has an account. Please log in with your password.", refusal.getMessage());
        assertEquals("blue-river7", given.passwordOf("ann@school.com"));
        assertNoEmails();
    }

    @Test
    void suchAnAddressIsEnoughForANewAccount() {
        var lee = new GoogleIdentity("lee-1", Email.of("lee@yahoo.com"), true, false);

        assertEquals("lee@yahoo.com", logIn.execute(lee).email().value());
    }

    /** The school gave Kim's address to a new teacher. */
    @Test
    void somebodyElseAtGoogleWithTheSameEmailOpensNothing() {
        logIn.execute(KIM);

        assertThrows(GoogleLoginRefusedException.class, () -> logIn.execute(person("new-1", "kim@school.com")));

        assertEquals(Optional.empty(), logins.findByGoogleId("new-1"));
    }

    @Test
    void anEmailThatGoogleHasNotCheckedIsRefused() {
        var unchecked = new GoogleIdentity("tom-1", Email.of("tom@school.com"), false, true);

        var refusal = assertThrows(GoogleEmailNotConfirmedException.class, () -> logIn.execute(unchecked));

        assertEquals("Google hasn't confirmed your email yet. Please register with a password.",
                refusal.getMessage());
        assertTrue(given.accounts.findById(3).isEmpty());
    }

    /** Two clicks: while this one was on its way, the other one made the account. */
    @Test
    void whoeverIsSecondAtTheSameMomentFindsTheAccountOfTheFirst() {
        var lee = new GoogleIdentity("lee-1", Email.of("lee@yahoo.com"), true, false);
        var twoClicks = new LogInWithGoogleUseCase(new GoogleLoginGateway() {
            @Override
            public Optional<Account> findByGoogleId(String googleId) {
                return logins.findByGoogleId(googleId);
            }

            @Override
            public Optional<Account> createIfEmailFree(GoogleIdentity person, Instant now) {
                logins.createIfEmailFree(person, now);
                return Optional.empty();
            }

            @Override
            public Optional<AddedGoogleLogin> addToAccount(GoogleIdentity person, Instant now) {
                return logins.addToAccount(person, now);
            }
        }, given.clock, given.background, given.emails);

        assertEquals("lee@yahoo.com", twoClicks.execute(lee).email().value());
        assertEquals("kim@school.com", twoClicks.execute(KIM).email().value());
        assertNoEmails();
    }

    @Test
    void needsAllItsParts() {
        assertThrows(IllegalArgumentException.class,
                () -> new LogInWithGoogleUseCase(null, given.clock, given.background, given.emails));
        assertThrows(IllegalArgumentException.class,
                () -> new LogInWithGoogleUseCase(logins, null, given.background, given.emails));
        assertThrows(IllegalArgumentException.class,
                () -> new LogInWithGoogleUseCase(logins, given.clock, null, given.emails));
        assertThrows(IllegalArgumentException.class,
                () -> new LogInWithGoogleUseCase(logins, given.clock, given.background, null));
    }

    private static GoogleIdentity person(String googleId, String email) {
        return new GoogleIdentity(googleId, Email.of(email), true, true);
    }

    /** Before the background work runs, nothing may have gone out: the page would wait for it. */
    private List<String> emails() {
        assertEquals(List.of(), given.emails.sent());
        given.background.doAll();
        return given.emails.sent();
    }

    private void assertNoEmails() {
        assertEquals(List.of(), emails());
    }
}
