package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.account.application.error.WrongLoginException;
import io.github.cellul4r.max_flow_racer.account.application.support.FakePasswordHasher;
import io.github.cellul4r.max_flow_racer.account.application.support.InMemoryAccounts;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** Logging in with an email and a password (FR-002). Ann has an account with the password blue-river7. */
class LogInUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final FakePasswordHasher hasher = new FakePasswordHasher();
    private final LogInUseCase logIn = new LogInUseCase(hasher, accounts);
    private final Account ann = accounts.createIfEmailFree(new NewAccount(
            Email.of("ann@school.com"), new PasswordHash("$test$blue-river7"), NOW)).orElseThrow();

    @Test
    void theRightEmailAndPasswordGiveTheAccount() {
        assertEquals(ann, logIn.execute(" Ann@School.com", "blue-river7"));
    }

    @Test
    void aWrongPasswordIsRefused() {
        assertThrows(WrongLoginException.class, () -> logIn.execute("ann@school.com", "blue-river8"));
    }

    /** Hashing takes as long as checking, so the time does not show that nobody has this email. */
    @Test
    void anUnknownEmailGetsTheSameAnswerAfterTheSameWork() {
        assertThrows(WrongLoginException.class, () -> logIn.execute("nobody@school.com", "blue-river7"));

        assertEquals(List.of(Password.of("blue-river7")), hasher.hashed());
    }

    /** No account can have these, so the answer is the same and not a list of the rules. */
    @ParameterizedTest
    @MethodSource("impossibleInputs")
    void whatNoAccountCanHaveGetsTheSameAnswer(String email, String password) {
        assertThrows(WrongLoginException.class, () -> logIn.execute(email, password));
    }

    @Test
    void needsAHasherAndTheSavedLogins() {
        assertThrows(IllegalArgumentException.class, () -> new LogInUseCase(null, accounts));
        assertThrows(IllegalArgumentException.class, () -> new LogInUseCase(hasher, null));
    }

    static Stream<Arguments> impossibleInputs() {
        return Stream.of(
                Arguments.of("ann", "blue-river7"),
                Arguments.of("ann@school.com", "short"),
                Arguments.of(null, "blue-river7"),
                Arguments.of("ann@school.com", null));
    }
}
