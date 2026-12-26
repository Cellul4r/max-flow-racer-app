package io.github.cellul4r.max_flow_racer.account.domain;

/** Which rule a typed password breaks, with the sentence the person sees. */
public enum PasswordProblem {
    MISSING("Enter a password."),
    TOO_WEAK("Use at least " + Password.MIN_LENGTH
            + " characters, with a number and a special character like ! or #."),
    TOO_LONG("Your password can be at most " + Password.MAX_LENGTH + " characters.");

    private final String message;

    PasswordProblem(String message) {
        this.message = message;
    }

    /** The sentence shown on the page. */
    public String message() {
        return message;
    }
}
