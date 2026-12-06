package io.github.cellul4r.max_flow_racer.livesession.domain;

/** Why a player may not join a session that exists, with the message they see. */
public enum JoinRefusal {
    ALREADY_STARTED("This game has already started."),
    FULL("This game is full."),
    NICKNAME_TAKEN("That nickname is already taken.");

    private final String message;

    JoinRefusal(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }
}
