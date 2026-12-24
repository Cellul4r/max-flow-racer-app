package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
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
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.application.support.InMemoryAccounts;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.EmailProblem;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordProblem;

/** Registering with an email and a password (FR-002). */
class RegisterAccountUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final PasswordHasher hasher = this::hash;
    private final List<Password> hashed = new ArrayList<>();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final RegisterAccountUseCase register = new RegisterAccountUseCase(hasher, accounts, clock);

    @Test
    void savesANewAccountWithTheHashOfItsPassword() {
        Account account = register.execute(" Ann@School.com", "blue-river7");

        assertEquals(new Account(1, Email.of("ann@school.com"), NOW), account);
        assertEquals(Map.of("ann@school.com", "$test$blue-river7"), accounts.hashesByEmail());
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
        assertEquals(List.of(), hashed);
        assertEquals(Map.of(), accounts.hashesByEmail());
    }

    @Test
    void needsAHasherAnAccountStoreAndAClock() {
        assertThrows(IllegalArgumentException.class, () -> new RegisterAccountUseCase(null, accounts, clock));
        assertThrows(IllegalArgumentException.class, () -> new RegisterAccountUseCase(hasher, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new RegisterAccountUseCase(hasher, accounts, null));
    }

    /** Shows which password it was given, which a real hash never does. */
    private PasswordHash hash(Password password) {
        hashed.add(password);
        return new PasswordHash("$test$" + password.value());
    }

    static Stream<Arguments> wrongInputs() {
        return Stream.of(
                Arguments.of("ann", "blue-river7", EmailProblem.INVALID, null),
                Arguments.of("ann@school.com", "short", null, PasswordProblem.TOO_WEAK),
                Arguments.of(null, null, EmailProblem.MISSING, PasswordProblem.MISSING));
    }
}
