package io.github.cellul4r.max_flow_racer.account.domain;

/** An account that can now also be opened with Google, and whether it lost its password for that. */
public record AddedGoogleLogin(Account account, boolean passwordRemoved) {

    public AddedGoogleLogin {
        if (account == null) {
            throw new IllegalArgumentException("A Google login needs an account");
        }
    }
}
