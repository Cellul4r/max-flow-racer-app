package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;

import io.github.cellul4r.max_flow_racer.livesession.application.live.AllowLiveSubscriptionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.IdentifyLiveViewerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionApi;

/**
 * The guard on every frame a browser sends (LS-6a). It only translates STOMP
 * into the two use cases: CONNECT asks who this is and keeps the answer as
 * the connection's user; SUBSCRIBE asks whether they may hear that channel;
 * SEND is refused, since only the server speaks in LS-6. A refusal throws, and
 * Spring answers with an ERROR frame and closes the connection.
 */
public final class LiveAccessInterceptor implements ChannelInterceptor {
    private final IdentifyLiveViewerUseCase identify;
    private final AllowLiveSubscriptionUseCase allow;

    public LiveAccessInterceptor(IdentifyLiveViewerUseCase identify, AllowLiveSubscriptionUseCase allow) {
        if (identify == null || allow == null) {
            throw new IllegalArgumentException("Live access dependencies must not be null");
        }
        this.identify = identify;
        this.allow = allow;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor frame = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (frame == null || frame.getCommand() == null) {
            return message;
        }
        switch (frame.getCommand()) {
            case CONNECT, STOMP -> frame.setUser(new LivePrincipal(identify.execute(seatToken(frame), hostId(frame))
                    .orElseThrow(LiveAccessRefusedException::notInGame)));
            case SUBSCRIBE -> requireAllowed(frame);
            case SEND -> throw LiveAccessRefusedException.serverOnly();
            default -> {
                // DISCONNECT, UNSUBSCRIBE, ACK, and NACK need no check.
            }
        }
        return message;
    }

    private void requireAllowed(StompHeaderAccessor frame) {
        if (!(frame.getUser() instanceof LivePrincipal principal)) {
            throw LiveAccessRefusedException.notInGame();
        }
        LiveTopics.parse(frame.getDestination())
                .filter(liveChannel -> allow.allows(principal.viewer(), liveChannel))
                .orElseThrow(LiveAccessRefusedException::notYourChannel);
    }

    private static Optional<String> seatToken(StompHeaderAccessor frame) {
        Map<String, Object> attributes = frame.getSessionAttributes();
        return attributes == null
                ? Optional.empty()
                : Optional.ofNullable(attributes.get(LiveHandshakeInterceptor.SEAT_TOKEN)).map(String.class::cast);
    }

    private static OptionalLong hostId(StompHeaderAccessor frame) {
        String header = frame.getFirstNativeHeader(LiveSessionApi.OWNER_HEADER);
        if (header == null) {
            return OptionalLong.empty();
        }
        try {
            return OptionalLong.of(Long.parseLong(header.strip()));
        } catch (NumberFormatException notANumber) {
            throw LiveAccessRefusedException.notInGame();
        }
    }
}
