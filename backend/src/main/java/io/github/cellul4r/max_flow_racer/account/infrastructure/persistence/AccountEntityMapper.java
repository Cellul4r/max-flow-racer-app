package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordLogin;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.AccountEntity;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.PasswordCredentialEntity;

/** Turns saved rows into an {@link Account} and what its login is checked against. */
final class AccountEntityMapper {
    private AccountEntityMapper() {
    }

    /** Uses {@code new Email}, not {@code Email.of}, so a bad row fails instead of being cleaned up. */
    static Account toDomain(AccountEntity entity) {
        return new Account(entity.getId(), new Email(entity.getEmail()), entity.getCreatedAt(),
                entity.isEmailConfirmed());
    }

    static PasswordLogin toPasswordLogin(AccountEntity account, PasswordCredentialEntity password) {
        return new PasswordLogin(toDomain(account), new PasswordHash(password.getPasswordHash()));
    }
}
