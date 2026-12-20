package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

/**
 * Why a live connection was refused (LS-6a). Its message becomes the ERROR
 * frame's message ({@link LiveErrorHandler}), after which the server closes
 * the connection.
 */
public final class LiveAccessRefusedException extends RuntimeException {

    private LiveAccessRefusedException(String message) {
        super(message);
    }

    /** Neither an active seat cookie nor a valid owner header came with CONNECT. */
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
}
