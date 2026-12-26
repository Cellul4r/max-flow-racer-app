package io.github.cellul4r.max_flow_racer.account.domain;

/** An account, and whether its owner can also log in with a password. Someone who came with Google may have none. */
public record AccountDetails(Account account, boolean hasPassword) {

    public AccountDetails {
        if (account == null) {
            throw new IllegalArgumentException("Account details need an account");
        }
    }
}
