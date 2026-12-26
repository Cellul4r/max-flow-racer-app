package io.github.cellul4r.max_flow_racer.livesession.domain.player;

/**
 * Why a player may not join a session that exists. Each constant carries the
 * sentence the player sees and the input it is about, so a new reason is one
 * new line and nothing else changes.
 */
public enum JoinRefusal {
    ALREADY_STARTED("This game has already started, so new players can't join.", "joinCode"),
    FULL("This game is full. It already has " + Lobby.CAPACITY + " players.", "joinCode"),
    NICKNAME_TAKEN("Someone in this game already has that nickname. Try another one.", "nickname");

    private final String message;
    private final String field;

    JoinRefusal(String message, String field) {
        this.message = message;
        this.field = field;
    }

    /** The sentence shown to the player. */
    public String message() {
        return message;
    }

    /** The join input the sentence belongs under: {@code joinCode} or {@code nickname}. */
    public String field() {
        return field;
    }
}
