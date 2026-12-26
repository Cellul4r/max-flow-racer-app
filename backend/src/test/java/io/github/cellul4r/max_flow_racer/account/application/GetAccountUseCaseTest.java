package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.account.application.error.NotLoggedInException;
import io.github.cellul4r.max_flow_racer.account.application.support.InMemoryAccounts;
import io.github.cellul4r.max_flow_racer.account.application.support.InMemoryGoogleLogins;
import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.AccountDetails;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.GoogleIdentity;
import io.github.cellul4r.max_flow_racer.account.domain.NewAccount;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** Who is logged in: a login remembers only the account's ID. */
class GetAccountUseCaseTest {
    private static final Instant TEN = Instant.parse("2026-12-26T10:00:00Z");

    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final GetAccountUseCase getAccount = new GetAccountUseCase(accounts);

    @Test
    void theIdOfALoginGivesItsAccount() {
        Account ann = save("ann@school.com");
        save("ben@school.com");

        assertEquals(new AccountDetails(ann, true), getAccount.execute(ann.id()));
    }

    @Test
    void someoneWhoCameWithGoogleHasNoPassword() {
        var kim = new GoogleIdentity("kim-1", Email.of("kim@school.com"), true, true);
        Account account = new InMemoryGoogleLogins(accounts).createIfEmailFree(kim, TEN).orElseThrow();

        assertEquals(new AccountDetails(account, false), getAccount.execute(account.id()));
    }

    /** The account was deleted while its login still ran. */
    @Test
    void aLoginWithoutAnAccountIsNoLogin() {
        var error = assertThrows(NotLoggedInException.class, () -> getAccount.execute(990_001));

        assertEquals("Please log in first.", error.getMessage());
    }

    @Test
    void needsTheAccounts() {
        assertThrows(IllegalArgumentException.class, () -> new GetAccountUseCase(null));
    }

    private Account save(String email) {
        return accounts.createIfEmailFree(new NewAccount(Email.of(email), new PasswordHash("$test$blue-river7"),
                TEN)).orElseThrow();
    }
}
