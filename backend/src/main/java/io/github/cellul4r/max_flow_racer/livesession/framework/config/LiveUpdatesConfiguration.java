package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import java.time.Clock;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnectionsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.PlayerConnectionsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.host.TrackHostPresenceUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.AllowLiveSubscriptionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.IdentifyLivePlayerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.TrackPlayerConnectionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.presentation.live.LiveAccessInterceptor;
import io.github.cellul4r.max_flow_racer.livesession.presentation.live.LiveConnectionListener;
import io.github.cellul4r.max_flow_racer.livesession.presentation.live.LiveErrorHandler;
import io.github.cellul4r.max_flow_racer.livesession.presentation.live.LiveHandshakeInterceptor;
import io.github.cellul4r.max_flow_racer.livesession.presentation.live.LiveTopics;
import io.github.cellul4r.max_flow_racer.livesession.presentation.live.StompLiveUpdatesPublisher;
import io.github.cellul4r.max_flow_racer.shared.presentation.DevelopmentHost;

/**
 * Live updates over STOMP (LS-6a). One endpoint, /api/live, under /api so the
 * seat cookie (Path=/api) rides on the handshake; Spring's default
 * same-origin check stays on, so another site's page cannot connect with a
 * player's cookie. Spring's in-memory broker serves the /topic channels,
 * which is enough for the one backend instance the architecture runs, and
 * sends heartbeats every 10 seconds each way so idle lobbies stay connected
 * behind Azure's ingress. Every inbound frame passes the access guard. The
 * use cases' announcements go out through {@link StompLiveUpdatesPublisher}.
 */
@Configuration
@EnableWebSocketMessageBroker
public class LiveUpdatesConfiguration implements WebSocketMessageBrokerConfigurer {
    static final String ENDPOINT = "/api/live";
    private static final long HEARTBEAT_MILLIS = 10_000;

    private final IdentifyLivePlayerUseCase identifyPlayer;
    private final AllowLiveSubscriptionUseCase allow;
    private final DevelopmentHost developmentHost;
    private final TaskScheduler heartbeats;

    /** The broker's own scheduler is made by the same Spring setup, so it is reached lazily. */
    public LiveUpdatesConfiguration(IdentifyLivePlayerUseCase identifyPlayer, AllowLiveSubscriptionUseCase allow,
            DevelopmentHost developmentHost,
            @Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler heartbeats) {
        this.identifyPlayer = identifyPlayer;
        this.allow = allow;
        this.developmentHost = developmentHost;
        this.heartbeats = heartbeats;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint(ENDPOINT).addInterceptors(new LiveHandshakeInterceptor());
        registry.setErrorHandler(new LiveErrorHandler());
    }

    /**
     * Each browser gets events in the order they were sent, which Spring does
     * not do by default: "the host is back" must never arrive before "the
     * host is away" (LS-7d).
     */
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.setPreservePublishOrder(true);
        registry.enableSimpleBroker(LiveTopics.PREFIX)
                .setHeartbeatValue(new long[] {HEARTBEAT_MILLIS, HEARTBEAT_MILLIS})
                .setTaskScheduler(heartbeats);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new LiveAccessInterceptor(identifyPlayer, allow, developmentHost));
    }

    /**
     * Spring's connection events go to the tracking: players' connects and
     * disconnects (LS-6e), and hosts watching their games' host channels (LS-7c).
     */
    @Bean
    LiveConnectionListener liveConnectionListener(TrackPlayerConnectionUseCase trackPlayers,
            TrackHostPresenceUseCase trackHosts, HostConnectionsGateway hostConnections) {
        return new LiveConnectionListener(trackPlayers, trackHosts, hostConnections);
    }

    /**
     * The use cases' announcements go out on the broker; a removed player and
     * a host whose login ended are told on their own connections through
     * Spring's WebSocket handler, which writes a frame at once.
     */
    @Bean
    StompLiveUpdatesPublisher liveUpdatesPublisher(SimpMessageSendingOperations brokerMessagingTemplate,
            @Qualifier("subProtocolWebSocketHandler") WebSocketHandler webSocketHandler, PlayerConnectionsGateway connections,
            Clock clock) {
        if (!(WebSocketHandlerDecorator.unwrap(webSocketHandler) instanceof MessageHandler toBrowsers)) {
            throw new IllegalStateException("Spring's STOMP WebSocket handler cannot write frames to a connection");
        }
        return new StompLiveUpdatesPublisher(brokerMessagingTemplate, toBrowsers, connections, clock);
    }
}
