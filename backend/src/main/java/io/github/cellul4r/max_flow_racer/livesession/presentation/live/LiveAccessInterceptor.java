package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.util.Optional;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;

import io.github.cellul4r.max_flow_racer.livesession.application.live.AllowLiveSubscriptionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.IdentifyLivePlayerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.LiveViewer;
import io.github.cellul4r.max_flow_racer.shared.presentation.DevelopmentHost;

/**
 * The guard on every frame a browser sends (LS-6a). It only translates STOMP
 * into the two use cases: CONNECT works out who this is and keeps the answer
 * as the connection's user; SUBSCRIBE asks whether they may hear that channel;
 * SEND is refused, since only the server speaks in LS-6. A refusal throws, and
 * Spring answers with an ERROR frame and closes the connection.
 *
 * <p>A browser can be a host's and a player's at once, and it sends both
 * cookies with every page. So a host page says so on CONNECT (HOST-AUTH HA-4)
 * and is identified by the login; every other page by its seat.
 */
public final class LiveAccessInterceptor implements ChannelInterceptor {
    private static final String PAGE_OF = "as";
    private static final String HOST = "host";

    private final IdentifyLivePlayerUseCase identifyPlayer;
    private final AllowLiveSubscriptionUseCase allow;
    private final DevelopmentHost developmentHost;

    public LiveAccessInterceptor(IdentifyLivePlayerUseCase identifyPlayer, AllowLiveSubscriptionUseCase allow,
            DevelopmentHost developmentHost) {
        if (identifyPlayer == null || allow == null || developmentHost == null) {
            throw new IllegalArgumentException("Live access dependencies must not be null");
        }
        this.identifyPlayer = identifyPlayer;
        this.allow = allow;
        this.developmentHost = developmentHost;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor frame = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (frame == null || frame.getCommand() == null) {
            return message;
        }
        switch (frame.getCommand()) {
            case CONNECT, STOMP -> frame.setUser(isHostPage(frame) ? host(frame) : player(frame));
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

    private static boolean isHostPage(StompHeaderAccessor frame) {
        return HOST.equals(frame.getFirstNativeHeader(PAGE_OF));
    }

    /** A real login comes first, as it does for every request. */
    private LivePrincipal host(StompHeaderAccessor frame) {
        return kept(frame, LiveHandshakeInterceptor.HOST_LOGIN, HostLogin.class)
                .map(login -> new LivePrincipal(new LiveViewer.Host(login.accountId()), Optional.of(login.loginId())))
                .orElseGet(() -> developmentHost(frame));
    }

    private LivePrincipal developmentHost(StompHeaderAccessor frame) {
        long account = developmentHost.accountFrom(frame.getFirstNativeHeader(DevelopmentHost.HEADER))
                .orElseThrow(LiveAccessRefusedException::notLoggedIn);
        return new LivePrincipal(new LiveViewer.Host(account));
    }

    private LivePrincipal player(StompHeaderAccessor frame) {
        return identifyPlayer.execute(kept(frame, LiveHandshakeInterceptor.SEAT_TOKEN, String.class))
                .map(LivePrincipal::new)
                .orElseThrow(LiveAccessRefusedException::notInGame);
    }

    /** What the handshake kept for this connection. */
    private static <T> Optional<T> kept(StompHeaderAccessor frame, String name, Class<T> type) {
        return Optional.ofNullable(frame.getSessionAttributes())
                .map(attributes -> attributes.get(name))
                .map(type::cast);
    }
}
