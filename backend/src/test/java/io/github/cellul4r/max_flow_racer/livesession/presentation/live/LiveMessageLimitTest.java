package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import io.github.cellul4r.max_flow_racer.support.PretendTime;

/** How much one page may send on its live connection (SEC-4), by a pretend clock. */
class LiveMessageLimitTest {
    private final PretendTime time = new PretendTime();
    private final LiveMessageLimit limit = new LiveMessageLimit(time);
    private final Map<String, Object> page = new ConcurrentHashMap<>();
    private final Map<String, Object> anotherPage = new ConcurrentHashMap<>();

    @Test
    void aFloodIsRefusedWithASentence() {
        passes(30, page);

        LiveAccessRefusedException refused = assertThrows(LiveAccessRefusedException.class,
                () -> send(StompCommand.SUBSCRIBE, page));

        assertEquals("Too many messages came from this page.", refused.getMessage());
        passes(30, anotherPage);
    }

    /** One packet can hold hundreds of messages, and Spring writes a line in the log for each one that is refused. */
    @Test
    void whatComesAfterwardsIsDroppedInSilence() {
        passes(30, page);
        assertThrows(LiveAccessRefusedException.class, () -> send(StompCommand.SEND, page));

        time.forward(Duration.ofMinutes(1));

        assertNull(send(StompCommand.SEND, page));
        assertNull(send(StompCommand.SUBSCRIBE, page));
        assertNull(send(StompCommand.DISCONNECT, page));
    }

    @Test
    void oneMoreMessageIsAllowedEachSecond() {
        passes(30, page);

        time.forward(Duration.ofSeconds(1));

        passes(1, page);
        assertThrows(LiveAccessRefusedException.class, () -> send(StompCommand.SUBSCRIBE, page));
    }

    /** A host's page listens to two channels and then only shows every 10 seconds that it is there, for 10 hours. */
    @Test
    void ourOwnPagesNeverNoticeIt() {
        send(StompCommand.CONNECT, page);
        send(StompCommand.SUBSCRIBE, page);
        send(StompCommand.SUBSCRIBE, page);

        for (int beat = 0; beat < 3_600; beat++) {
            time.forward(Duration.ofSeconds(10));
            Message<byte[]> alive = messageWith(StompHeaderAccessor.createForHeartbeat(), page);
            assertSame(alive, limit.preSend(alive, null));
        }
    }

    /** Spring itself says DISCONNECT for a closed connection. To refuse that would write an error in the log. */
    @Test
    void theGoodbyeOfAClosedConnectionAlwaysArrives() {
        passes(30, page);
        passes(30, anotherPage);
        assertThrows(LiveAccessRefusedException.class, () -> send(StompCommand.SEND, page));

        page.put(LiveConnectionLimits.CLOSED, true);
        anotherPage.put(LiveConnectionLimits.CLOSED, true);

        passes(1, StompCommand.DISCONNECT, page);
        passes(1, StompCommand.DISCONNECT, anotherPage);
    }

    /** What the server says to itself belongs to no connection. */
    @Test
    void messagesWithoutAConnectionAreNotCounted() {
        passes(100, StompCommand.SEND, null);
    }

    private void passes(int messages, Map<String, Object> connection) {
        passes(messages, StompCommand.SUBSCRIBE, connection);
    }

    private void passes(int messages, StompCommand command, Map<String, Object> connection) {
        for (int i = 0; i < messages; i++) {
            Message<byte[]> message = messageWith(StompHeaderAccessor.create(command), connection);
            assertSame(message, limit.preSend(message, null), "message " + (i + 1));
        }
    }

    private Message<?> send(StompCommand command, Map<String, Object> connection) {
        return limit.preSend(messageWith(StompHeaderAccessor.create(command), connection), null);
    }

    private static Message<byte[]> messageWith(StompHeaderAccessor headers, Map<String, Object> connection) {
        headers.setSessionAttributes(connection);
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }
}
