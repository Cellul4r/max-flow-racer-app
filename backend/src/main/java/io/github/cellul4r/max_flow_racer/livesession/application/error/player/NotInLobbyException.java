package io.github.cellul4r.max_flow_racer.livesession.application.error.player;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.ConflictException;

/** The action is only allowed while the game is still in its lobby. */
public final class NotInLobbyException extends ConflictException {
    @Serial
    private static final long serialVersionUID = 1L;

    private NotInLobbyException(String message) {
        super(message);
    }

    /** A player tried to change their avatar after the game started. */
    public static NotInLobbyException forAvatarChange() {
        return new NotInLobbyException("You can only change your avatar before the game starts.");
    }

    /** A player tried to leave after the game started; they stay, so the results keep them (FR-113). */
    public static NotInLobbyException forLeaving() {
        return new NotInLobbyException("You can only leave before the first round starts.");
    }

    /** A host tried to remove a player after the game started (FR-034). */
    public static NotInLobbyException forRemoval() {
        return new NotInLobbyException("You can only remove players before the first round starts.");
    }
}
