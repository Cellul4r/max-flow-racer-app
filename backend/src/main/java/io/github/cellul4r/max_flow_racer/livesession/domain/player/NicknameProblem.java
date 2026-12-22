package io.github.cellul4r.max_flow_racer.livesession.domain.player;

/**
 * Which nickname rule a typed nickname breaks, with the sentence the player
 * sees. Each constant carries its own sentence, so a new rule is one new line.
 */
public enum NicknameProblem {
    EMPTY("Enter a nickname."),
    TOO_LONG("Your nickname can be at most " + Nickname.MAX_LENGTH + " characters."),
    CONTROL_CHARACTER("Your nickname can't contain line breaks or tabs.");

    private final String message;

    NicknameProblem(String message) {
        this.message = message;
    }

    /** The sentence shown to the player. */
    public String message() {
        return message;
    }
}
