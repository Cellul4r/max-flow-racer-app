package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecoratorFactory;

/**
 * The door of the live connections (WEB-SECURITY SEC-4). An open connection
 * takes some of the server's memory for as long as it likes. So one internet
 * address may have only so many, and whoever doesn't say in time who they are
 * is closed.
 *
 * <p>Our pages try again by themselves when they are refused, and those that
 * are already connected never notice.
 */
public final class LiveConnectionLimits implements WebSocketHandlerDecoratorFactory {
    /**
     * A player needs one. When the Wi-Fi breaks down, the old one still counts
     * for half a minute, until the server notices that nobody answers.
     */
    public static final int FOR_EACH_PLAYER = 4;
    static final Duration TIME_TO_SAY_WHO = Duration.ofSeconds(10);
    /** Kept with the connection once {@link LiveAccessInterceptor} knows whose page it is. */
    static final String SAID_WHO = "liveSaidWho";
    /** Kept with the connection once it is over, for {@link LiveMessageLimit}. */
    static final String CLOSED = "liveClosed";
    private static final String COUNTED_FOR = "liveCountedFor";

    private final int most;
    private final TaskScheduler later;
    private final Map<String, Integer> open = new ConcurrentHashMap<>();

    public LiveConnectionLimits(int playersPerAddress, TaskScheduler later) {
        this.most = FOR_EACH_PLAYER * playersPerAddress;
        this.later = later;
    }

    @Override
    public WebSocketHandler decorate(WebSocketHandler spring) {
        return new Door(spring);
    }

    /** How many addresses have an open connection. */
    int addresses() {
        return open.size();
    }

    /** Counts first and looks then, so many at the same moment can't all see the last free place. */
    private boolean findsAPlace(String address) {
        if (open.merge(address, 1, Integer::sum) <= most) {
            return true;
        }
        leaves(address);
        return false;
    }

    private void leaves(String address) {
        open.computeIfPresent(address, (same, connections) -> connections == 1 ? null : connections - 1);
    }

    /** Spring has such a check too, but a single character is enough for it. */
    private static void closeUnlessKnown(WebSocketSession page) {
        if (page.isOpen() && !page.getAttributes().containsKey(SAID_WHO)) {
            try {
                page.close(CloseStatus.POLICY_VIOLATION);
            } catch (IOException alreadyGone) {
                // That is what we want.
            }
        }
    }

    private final class Door extends WebSocketHandlerDecorator {
        private Door(WebSocketHandler spring) {
            super(spring);
        }

        @Override
        public void afterConnectionEstablished(WebSocketSession page) throws Exception {
            String address = (String) page.getAttributes().get(LiveHandshakeInterceptor.ADDRESS);
            if (!findsAPlace(address)) {
                page.close(CloseStatus.SERVICE_OVERLOAD);
                return;
            }
            page.getAttributes().put(COUNTED_FOR, address);
            later.schedule(() -> closeUnlessKnown(page), later.getClock().instant().plus(TIME_TO_SAY_WHO));
            super.afterConnectionEstablished(page);
        }

        @Override
        public void handleMessage(WebSocketSession page, WebSocketMessage<?> message) throws Exception {
            if (page.getAttributes().containsKey(COUNTED_FOR)) {
                super.handleMessage(page, message);
            }
        }

        @Override
        public void afterConnectionClosed(WebSocketSession page, CloseStatus why) throws Exception {
            Object address = page.getAttributes().remove(COUNTED_FOR);
            if (address != null) {
                leaves((String) address);
                page.getAttributes().put(CLOSED, true);
                super.afterConnectionClosed(page, why);
            }
        }
    }
}
