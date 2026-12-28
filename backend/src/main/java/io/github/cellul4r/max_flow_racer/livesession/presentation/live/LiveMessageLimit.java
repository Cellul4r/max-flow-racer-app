package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.time.Duration;
import java.util.Map;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;
import io.github.cellul4r.max_flow_racer.shared.limits.Limit;

/**
 * How much one page may send on its live connection (WEB-SECURITY SEC-4). Our
 * pages say who they are and what they want to hear, and then only every 10
 * seconds that they are still there. Whoever sends far more is refused, which
 * closes this one connection.
 *
 * <p>It counts the messages and not the packets they come in, because one
 * packet can hold hundreds of them, and the server asks the database for each
 * channel that somebody wants to hear.
 */
public final class LiveMessageLimit implements ChannelInterceptor {
    private static final Limit MESSAGES = new Limit(30, 1, Duration.ofSeconds(1));
    private static final String BUCKET = "liveMessages";
    private static final String REFUSED = "liveTooManyMessages";

    private final TimeMeter time;

    public LiveMessageLimit(TimeMeter time) {
        this.time = time;
    }

    /**
     * The first message too many is answered. Those behind it in the same
     * packet are dropped in silence, or each would fill a line of the log.
     *
     * <p>Once a connection is closed, only Spring still speaks for it: it says
     * goodbye to the broker. To refuse that would write an error in the log.
     */
    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        Map<String, Object> connection = SimpMessageHeaderAccessor.getSessionAttributes(message.getHeaders());
        if (connection == null || connection.containsKey(LiveConnectionLimits.CLOSED)) {
            return message;
        }
        if (connection.containsKey(REFUSED)) {
            return null;
        }
        var bucket = (Bucket) connection.computeIfAbsent(BUCKET, first -> MESSAGES.newBucket(time));
        if (bucket.tryConsume(1)) {
            return message;
        }
        connection.put(REFUSED, true);
        throw LiveAccessRefusedException.tooManyMessages();
    }
}
