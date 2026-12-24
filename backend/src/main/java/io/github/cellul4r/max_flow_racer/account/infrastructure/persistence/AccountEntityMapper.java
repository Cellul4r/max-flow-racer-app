package io.github.cellul4r.max_flow_racer.account.infrastructure.persistence;

import io.github.cellul4r.max_flow_racer.account.domain.Account;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.entity.AccountEntity;

/** Turns a saved row into an {@link Account}. */
final class AccountEntityMapper {
    private AccountEntityMapper() {
    }

    /** Uses {@code new Email}, not {@code Email.of}, so a bad row fails instead of being cleaned up. */
    static Account toDomain(AccountEntity entity) {
        return new Account(entity.getId(), new Email(entity.getEmail()), entity.getCreatedAt());
    }
}
