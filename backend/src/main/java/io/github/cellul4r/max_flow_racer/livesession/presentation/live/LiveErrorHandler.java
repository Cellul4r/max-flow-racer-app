package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

/**
 * Writes the ERROR frame for a refused or failed frame (LS-6a): a refusal's
 * player-facing sentence, and for anything else a general one, never the
 * exception's own text. ERROR frames the server composes itself, such as
 * telling a removed player (LS-6b), pass through unchanged: Spring hands them
 * to this handler too, without a cause. Spring closes the connection after
 * sending either.
 */
public final class LiveErrorHandler extends StompSubProtocolErrorHandler {
    static final String GENERAL_ERROR = "Live updates stopped. Reload the page to reconnect.";

    @Override
    protected Message<byte[]> handleInternal(StompHeaderAccessor errorHeaders, byte[] errorPayload, Throwable cause,
            StompHeaderAccessor clientHeaders) {
        if (cause == null) {
            return super.handleInternal(errorHeaders, errorPayload, null, clientHeaders);
        }
        errorHeaders.setMessage(refusalIn(cause));
        return super.handleInternal(errorHeaders, new byte[0], cause, clientHeaders);
    }

    private static String refusalIn(Throwable cause) {
        for (Throwable current = cause; current != null; current = current.getCause()) {
            if (current instanceof LiveAccessRefusedException refusal) {
                return refusal.getMessage();
            }
        }
        return GENERAL_ERROR;
    }
}
