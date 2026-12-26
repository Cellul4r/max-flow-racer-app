package io.github.cellul4r.max_flow_racer.account.domain;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The email a host registers and logs in with (FR-002), saved in one form:
 * without spaces around it and in lower case, so "Ann@School.com" and
 * "ann@school.com" are one account. At most {@value #MAX_LENGTH} characters.
 */
public record Email(String value) {
    public static final int MAX_LENGTH = 254;

    private static final String DOMAIN_PART = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
    /**
     * What browsers accept in an email input, plus a required dot after the @.
     * It has no commas, brackets, spaces or line breaks, so an email can never
     * add another receiver to the messages sent to it.
     */
    private static final Pattern SHAPE = Pattern.compile(
            "[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@" + DOMAIN_PART + "(?:\\." + DOMAIN_PART + ")+");

    public Email {
        if (validate(value).isPresent() || !value.equals(clean(value))) {
            throw new IllegalArgumentException("Email must be a valid, trimmed, lower-case email");
        }
    }

    /** The email as typed, without the spaces around it and in lower case. */
    public static Email of(String raw) {
        return new Email(clean(raw));
    }

    /** Which rule the typed email breaks; empty when it is valid. The single home of the email rules. */
    public static Optional<EmailProblem> validate(String raw) {
        String email = clean(raw);
        if (email.isEmpty()) {
            return Optional.of(EmailProblem.MISSING);
        }
        // The length comes first: the pattern would run out of stack on a huge text.
        if (email.length() > MAX_LENGTH || !SHAPE.matcher(email).matches()) {
            return Optional.of(EmailProblem.INVALID);
        }
        return Optional.empty();
    }

    private static String clean(String raw) {
        return raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
    }
}
