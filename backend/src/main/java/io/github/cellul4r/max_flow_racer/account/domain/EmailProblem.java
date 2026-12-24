package io.github.cellul4r.max_flow_racer.account.domain;

/** Which rule a typed email breaks, with the sentence the person sees. */
public enum EmailProblem {
    MISSING("Enter your email."),
    INVALID("Enter a valid email, like ann@school.com.");

    private final String message;

    EmailProblem(String message) {
        this.message = message;
    }

    /** The sentence shown on the page. */
    public String message() {
        return message;
    }
}
