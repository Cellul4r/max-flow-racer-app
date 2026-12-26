package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

/** What a live event says happened (LS-6); its {@code type} in the JSON envelope. */
public enum LiveEventType {
    /** A new player took a seat; data is their lobby line. */
    PLAYER_JOINED,
    /** A player chose another avatar; data is their lobby line. */
    AVATAR_CHANGED,
    /** The host removed a player; data names them. */
    PLAYER_REMOVED,
    /** The host started a round; data is the round with its countdown, start, and deadline times. */
    COUNTDOWN_STARTED,
    /** The host skipped the rest of the countdown; data is the round with its new start and deadline times. */
    COUNTDOWN_SKIPPED,
    /** A round ended; data is its results, with how it ended. */
    ROUND_ENDED,
    /** The last round ended; data is the game's final results. */
    GAME_FINISHED,
    /** A player finished, so the round's live board changed; host only; data is the board (LS-6d). */
    SCOREBOARD_CHANGED,
    /** A player's first connection opened or their last one closed; host only; data names them (LS-6e). */
    PLAYER_CONNECTION,
    /** The host is watching again after players were told to wait (LS-7c); data is empty. */
    HOST_BACK,
    /** The host has been away for the grace, so players wait for them (LS-7d); data says since when. */
    HOST_AWAY,
    /** The game closed before its last round (LS-7d, LS-8); data is the standings so far, and the game view says why. */
    GAME_CLOSED
}
