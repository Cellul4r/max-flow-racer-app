package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.account.application.error.EmailAlreadyUsedException;
import io.github.cellul4r.max_flow_racer.account.application.error.InvalidRegistrationException;
import io.github.cellul4r.max_flow_racer.account.application.support.FakePasswordHasher;
import io.github.cellul4r.max_flow_racer.account.application.support.InMemoryAccounts;
import io.github.cellul4r.max_flow_racer.account.application.support.InMemoryEmailLinks;
import io.github.cellul4r.max_flow_racer.account.application.support.SentEmails;
import io.github.cellul4r.max_flow_racer.account.application.support.WaitingWork;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.EmailProblem;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordProblem;

/** Registering with an email and a password (FR-002). */
class RegisterAccountUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final FakePasswordHasher hasher = new FakePasswordHasher();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryEmailLinks savedLinks = new InMemoryEmailLinks(accounts);
    private final EmailLinks links = new EmailLinks(savedLinks, new SecureRandom(), clock);
    private final WaitingWork background = new WaitingWork();
    private final SentEmails emails = new SentEmails();
    private final RegisterAccountUseCase register =
            new RegisterAccountUseCase(hasher, accounts, clock, links, background, emails);

    @Test
    void savesANewAccountWithTheHashOfItsPassword() {
        Account account = register.execute(" Ann@School.com", "blue-river7");

        assertEquals(new Account(1, Email.of("ann@school.com"), NOW, false), account);
        assertEquals(Map.of("ann@school.com", "$test$blue-river7"), accounts.hashesByEmail());
    }

    /** They can host at once; the link only proves that the email is theirs. */
    @Test
    void theNewOwnerGetsALinkToConfirmTheirEmailAfterThePageGotItsAnswer() {
        register.execute("ann@school.com", "blue-river7");
        assertEquals(List.of(), emails.sent());

        background.doAll();

        assertEquals(List.of("confirm: ann@school.com"), emails.sent());
        new ConfirmEmailUseCase(savedLinks, clock).execute(emails.lastLink());
        assertTrue(accounts.findById(1).orElseThrow().emailConfirmed());
    }

    @Test
    void oneEmailRegistersOnceHoweverItIsTyped() {
        register.execute("ann@school.com", "blue-river7");

        assertThrows(EmailAlreadyUsedException.class, () -> register.execute("ANN@school.com", "red-river8"));

        assertEquals(Map.of("ann@school.com", "$test$blue-river7"), accounts.hashesByEmail());
    }

    @ParameterizedTest
    @MethodSource("wrongInputs")
    void namesEveryWrongFieldAndSavesNothing(String email, String password, EmailProblem emailProblem,
            PasswordProblem passwordProblem) {
        var refused = assertThrows(InvalidRegistrationException.class, () -> register.execute(email, password));

        assertEquals(Optional.ofNullable(emailProblem), refused.emailProblem());
        assertEquals(Optional.ofNullable(passwordProblem), refused.passwordProblem());
        assertEquals(List.of(), hasher.hashed());
        background.doAll();
        assertEquals(List.of(), emails.sent());
        assertEquals(Map.of(), accounts.hashesByEmail());
    }

    @Test
    void needsAllItsParts() {
        assertThrows(IllegalArgumentException.class,
                () -> new RegisterAccountUseCase(null, accounts, clock, links, background, emails));
        assertThrows(IllegalArgumentException.class,
                () -> new RegisterAccountUseCase(hasher, null, clock, links, background, emails));
        assertThrows(IllegalArgumentException.class,
                () -> new RegisterAccountUseCase(hasher, accounts, null, links, background, emails));
        assertThrows(IllegalArgumentException.class,
                () -> new RegisterAccountUseCase(hasher, accounts, clock, null, background, emails));
        assertThrows(IllegalArgumentException.class,
                () -> new RegisterAccountUseCase(hasher, accounts, clock, links, null, emails));
        assertThrows(IllegalArgumentException.class,
                () -> new RegisterAccountUseCase(hasher, accounts, clock, links, background, null));
    }

    static Stream<Arguments> wrongInputs() {
        return Stream.of(
                Arguments.of("ann", "blue-river7", EmailProblem.INVALID, null),
                Arguments.of("ann@school.com", "short", null, PasswordProblem.TOO_WEAK),
                Arguments.of(null, null, EmailProblem.MISSING, PasswordProblem.MISSING));
    }
}
