package io.github.cellul4r.max_flow_racer.livesession.domain.round;

/**
 * Why the host may not start or end a round now. Each constant carries the
 * sentence the host sees, so a new reason is one new line and nothing else
 * changes.
 */
public enum RoundControlRefusal {
    NO_SUCH_ROUND("This game has no round with that number."),
    GAME_FINISHED("This game has finished."),
    ROUND_RUNNING("A round is still running. End it before starting another one."),
    NOT_NEXT_ROUND("Rounds start in order. Start the next round instead."),
    NO_PLAYERS("Wait for at least one player to join."),
    ROUND_NOT_STARTED("That round hasn't started yet."),
    ROUND_ALREADY_ENDED("That round has already ended.");

    private final String message;

    RoundControlRefusal(String message) {
        this.message = message;
    }

    /** The sentence shown to the host. */
    public String message() {
        return message;
    }
}
