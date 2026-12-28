package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

/**
 * Why a live connection was refused (LS-6a). Its message becomes the ERROR
 * frame's message ({@link LiveErrorHandler}), after which the server closes
 * the connection.
 */
public final class LiveAccessRefusedException extends RuntimeException {
    /** Also for a page that is already connected when its login ends. */
    static final String LOG_IN_FIRST = "Please log in first.";

    private LiveAccessRefusedException(String message) {
        super(message);
    }

    /** A host page connected from a browser without a login (HOST-AUTH HA-4). */
    public static LiveAccessRefusedException notLoggedIn() {
        return new LiveAccessRefusedException(LOG_IN_FIRST);
    }

    /** No active seat cookie came with a player page's CONNECT. */
    public static LiveAccessRefusedException notInGame() {
        return new LiveAccessRefusedException("You're not in this game. Enter the game PIN to join.");
    }

    /** SUBSCRIBE to a channel of another game, the host's channel, or no channel at all. */
    public static LiveAccessRefusedException notYourChannel() {
        return new LiveAccessRefusedException("You can't listen to that game.");
    }

    /** The browser sent a message: in LS-6 only the server speaks. */
    public static LiveAccessRefusedException serverOnly() {
        return new LiveAccessRefusedException("Live updates only go from the server to you.");
    }

    /** Far more messages than our pages ever send (SEC-4). */
    public static LiveAccessRefusedException tooManyMessages() {
        return new LiveAccessRefusedException("Too many messages came from this page.");
    }
}
