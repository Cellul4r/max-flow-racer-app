package io.github.cellul4r.max_flow_racer.account.domain;

import java.text.Normalizer;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The password a host types when registering or logging in (FR-002):
 * {@value #MIN_LENGTH} to {@value #MAX_LENGTH} characters with a number and a
 * special character, counted as Unicode code points so an emoji counts as
 * one. Spaces are kept as typed. It is never saved, only its hash is, and
 * {@link #toString()} hides it so it never reaches a log.
 */
public record Password(String value) {
    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 128;

    /** Punctuation or a symbol. "Not a letter or a digit" would also find Thai vowel marks and spaces. */
    private static final Pattern SPECIAL = Pattern.compile("[\\p{P}\\p{S}]");

    public Password {
        if (validate(value).isPresent() || !value.equals(clean(value))) {
            throw new IllegalArgumentException("Password must follow the password rules");
        }
    }

    /** The password as typed, with each letter written in one way whatever keyboard sent it. */
    public static Password of(String raw) {
        return new Password(clean(raw));
    }

    /** Which rule the typed password breaks; empty when it is valid. The single home of the password rules. */
    public static Optional<PasswordProblem> validate(String raw) {
        String password = clean(raw);
        if (password.isEmpty()) {
            return Optional.of(PasswordProblem.MISSING);
        }
        int length = password.codePointCount(0, password.length());
        if (length > MAX_LENGTH) {
            return Optional.of(PasswordProblem.TOO_LONG);
        }
        if (length < MIN_LENGTH || !hasNumber(password) || !hasSpecialCharacter(password)) {
            return Optional.of(PasswordProblem.TOO_WEAK);
        }
        return Optional.empty();
    }

    @Override
    public String toString() {
        return "Password[value=<hidden>]";
    }

    private static boolean hasNumber(String password) {
        return password.codePoints().anyMatch(Character::isDigit);
    }

    private static boolean hasSpecialCharacter(String password) {
        return SPECIAL.matcher(password).find();
    }

    /** Some keyboards send é as one character, others as e and an accent. */
    private static String clean(String raw) {
        return raw == null ? "" : Normalizer.normalize(raw, Normalizer.Form.NFC);
    }
}
