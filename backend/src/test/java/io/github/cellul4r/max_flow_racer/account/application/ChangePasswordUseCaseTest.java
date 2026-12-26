package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.account.application.error.InvalidNewPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.SamePasswordException;
import io.github.cellul4r.max_flow_racer.account.application.error.WrongCurrentPasswordException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.application.support.FakePasswordHasher;
import io.github.cellul4r.max_flow_racer.account.application.support.InMemoryAccounts;
import io.github.cellul4r.max_flow_racer.account.application.support.SentEmails;
import io.github.cellul4r.max_flow_racer.account.application.support.WaitingWork;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordProblem;

/** Changing the password (HOST-AUTH HA-2e). Ann has an account with the password blue-river7. */
class ChangePasswordUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final FakePasswordHasher hasher = new FakePasswordHasher();
    private final WaitingWork background = new WaitingWork();
    private final SentEmails emails = new SentEmails();
    private final ChangePasswordUseCase changePassword =
            new ChangePasswordUseCase(hasher, accounts, background, emails);
    private final Account ann = accounts.createIfEmailFree(new NewAccount(
            Email.of("ann@school.com"), new PasswordHash("$test$blue-river7"), NOW)).orElseThrow();

    @Test
    void theRightPasswordIsReplacedAndEveryLoginEnds() {
        assertEquals(ann, changePassword.execute(ann.id(), "blue-river7", "green-lake8"));

        assertEquals(Map.of("ann@school.com", "$test$green-lake8"), accounts.hashesByEmail());
        assertEquals(List.of(ann.id()), accounts.loginsEnded());
    }

    /** The owner reads it when somebody else did it. The email service can be slow, so the page doesn't wait. */
    @Test
    void theOwnerGetsAnEmailAfterThePageGotItsAnswer() {
        changePassword.execute(ann.id(), "blue-river7", "green-lake8");
        assertEquals(List.of(), emails.sent());

        background.doAll();

        assertEquals(List.of("password changed: ann@school.com"), emails.sent());
    }

    /** Whoever sits down at an open computer doesn't know it. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "blue-river8", "short"})
    void aWrongCurrentPasswordChangesNothing(String current) {
        assertThrows(WrongCurrentPasswordException.class,
                () -> changePassword.execute(ann.id(), current, "green-lake8"));

        nothingChanged();
    }

    @Test
    void aNewPasswordThatBreaksARuleChangesNothing() {
        var refused = assertThrows(InvalidNewPasswordException.class,
                () -> changePassword.execute(ann.id(), "blue-river7", "greenlake"));

        assertEquals(PasswordProblem.TOO_WEAK.message(), refused.getMessage());
        nothingChanged();
    }

    /** Otherwise someone could think they are safe again while the password that others know still works. */
    @Test
    void theSamePasswordIsNoChange() {
        assertThrows(SamePasswordException.class,
                () -> changePassword.execute(ann.id(), "blue-river7", "blue-river7"));

        nothingChanged();
    }

    /** Only someone who knows the password learns that it is the same one. */
    @Test
    void aWrongCurrentPasswordTypedTwiceIsStillWrong() {
        assertThrows(WrongCurrentPasswordException.class,
                () -> changePassword.execute(ann.id(), "blue-river8", "blue-river8"));
    }

    @Test
    void anAccountWithoutAPasswordHasNoneToChange() {
        assertThrows(WrongCurrentPasswordException.class,
                () -> changePassword.execute(ann.id() + 1, "blue-river7", "green-lake8"));
    }

    /** Hashing is slow, so on another device the password can change at the same moment. The first change wins. */
    @Test
    void ofTwoChangesAtTheSameMomentTheSecondIsRefused() {
        var slowHasher = new PasswordHasher() {
            @Override
            public PasswordHash hash(Password password) {
                accounts.changeAndEndLogins(ann.id(), new PasswordHash("$test$blue-river7"),
                        new PasswordHash("$test$red-hill9"));
                return hasher.hash(password);
            }

            @Override
            public boolean matches(Password password, PasswordHash hash) {
                return hasher.matches(password, hash);
            }
        };

        assertThrows(WrongCurrentPasswordException.class, () -> new ChangePasswordUseCase(
                slowHasher, accounts, background, emails).execute(ann.id(), "blue-river7", "green-lake8"));
        assertEquals(Map.of("ann@school.com", "$test$red-hill9"), accounts.hashesByEmail());
        background.doAll();
        assertEquals(List.of(), emails.sent());
    }

    @Test
    void needsAllItsParts() {
        assertThrows(IllegalArgumentException.class,
                () -> new ChangePasswordUseCase(null, accounts, background, emails));
        assertThrows(IllegalArgumentException.class,
                () -> new ChangePasswordUseCase(hasher, null, background, emails));
        assertThrows(IllegalArgumentException.class,
                () -> new ChangePasswordUseCase(hasher, accounts, null, emails));
        assertThrows(IllegalArgumentException.class,
                () -> new ChangePasswordUseCase(hasher, accounts, background, null));
    }

    private void nothingChanged() {
        assertEquals(Map.of("ann@school.com", "$test$blue-river7"), accounts.hashesByEmail());
        assertEquals(List.of(), hasher.hashed());
        assertEquals(List.of(), accounts.loginsEnded());
        background.doAll();
        assertEquals(List.of(), emails.sent());
    }
}
