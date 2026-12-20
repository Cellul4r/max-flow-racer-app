package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

/** LS-6a/b: what the ERROR frame says, and that the server's own ERROR frames keep their words. */
class LiveErrorHandlerTest {
    private final LiveErrorHandler handler = new LiveErrorHandler();

    @Test
    void aRefusalSaysItsSentenceEvenWhenWrapped() {
        Throwable wrapped = new MessageDeliveryException(frame(StompCommand.SUBSCRIBE), "Failed to send",
                LiveAccessRefusedException.notYourChannel());

        assertEquals("You can't listen to that game.", messageOf(handler.handleClientMessageProcessingError(
                frame(StompCommand.SUBSCRIBE), wrapped)));
    }

    @Test
    void anyOtherFailureSaysAGeneralSentenceNotTheExceptionsText() {
        assertEquals(LiveErrorHandler.GENERAL_ERROR, messageOf(handler.handleClientMessageProcessingError(
                frame(StompCommand.SUBSCRIBE), new IllegalStateException("table session_rounds is locked"))));
    }

    @Test
    void theServersOwnErrorFrameKeepsItsMessage() {
        StompHeaderAccessor removed = StompHeaderAccessor.create(StompCommand.ERROR);
        removed.setMessage("You were removed from this game.");
        removed.setLeaveMutable(true);

        assertEquals("You were removed from this game.", messageOf(handler.handleErrorMessageToClient(
                MessageBuilder.createMessage(new byte[0], removed.getMessageHeaders()))));
    }

    private static Message<byte[]> frame(StompCommand command) {
        StompHeaderAccessor headers = StompHeaderAccessor.create(command);
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }

    private static String messageOf(Message<byte[]> error) {
        return StompHeaderAccessor.wrap(error).getMessage();
    }
}
