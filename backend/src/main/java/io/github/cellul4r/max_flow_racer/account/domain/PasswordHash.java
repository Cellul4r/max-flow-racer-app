package io.github.cellul4r.max_flow_racer.account.domain;

import java.util.regex.Pattern;

/**
 * What the database keeps instead of a {@link Password}: the hash as text,
 * starting with its method, such as {@code $argon2id$}. A plain password is
 * refused, and {@link #toString()} hides the value so it never reaches a log.
 */
public record PasswordHash(String value) {
    private static final Pattern SHAPE = Pattern.compile("\\$[a-z0-9-]+\\$\\S+");

    public PasswordHash {
        if (value == null || !SHAPE.matcher(value).matches()) {
            throw new IllegalArgumentException("Password hash must start with its method, such as $argon2id$");
        }
    }

    @Override
    public String toString() {
        return "PasswordHash[value=<hidden>]";
    }
}
