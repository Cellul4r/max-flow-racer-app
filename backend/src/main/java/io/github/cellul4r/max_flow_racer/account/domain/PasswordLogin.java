package io.github.cellul4r.max_flow_racer.account.domain;

/** What a password login is checked against: an account and the hash of its password. */
public record PasswordLogin(Account account, PasswordHash passwordHash) {

    public PasswordLogin {
        if (account == null || passwordHash == null) {
            throw new IllegalArgumentException("A password login needs an account and a password hash");
        }
    }
}
