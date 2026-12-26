package io.github.cellul4r.max_flow_racer.shared.presentation;

import java.util.OptionalLong;

/**
 * The shortcut for development (HOST-AUTH): while the login pages don't exist,
 * the frontend says who the host is in a header, without a login. Everything
 * that reads the header asks here, so one setting switches it off everywhere.
 * It must never be on in a server that others can reach.
 */
public record DevelopmentHost(boolean enabled) {
    public static final String HEADER = "X-Owner-Id";

    /** The account that the header names, or nobody when the shortcut is off or the header isn't an account number. */
    public OptionalLong accountFrom(String header) {
        if (!enabled || header == null) {
            return OptionalLong.empty();
        }
        try {
            long accountId = Long.parseLong(header.strip());
            return accountId > 0 ? OptionalLong.of(accountId) : OptionalLong.empty();
        } catch (NumberFormatException notANumber) {
            return OptionalLong.empty();
        }
    }
}
