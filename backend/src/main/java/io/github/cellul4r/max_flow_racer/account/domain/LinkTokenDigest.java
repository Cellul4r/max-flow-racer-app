package io.github.cellul4r.max_flow_racer.account.domain;

import java.util.regex.Pattern;

/** The SHA-256 of a {@link LinkToken} as 64 lowercase hex characters: what the database stores. */
public record LinkTokenDigest(String value) {
    private static final Pattern LOWERCASE_HEX_64 = Pattern.compile("[0-9a-f]{64}");

    public LinkTokenDigest {
        if (value == null || !LOWERCASE_HEX_64.matcher(value).matches()) {
            throw new IllegalArgumentException("Link token digest must be 64 lowercase hex characters");
        }
    }
}
