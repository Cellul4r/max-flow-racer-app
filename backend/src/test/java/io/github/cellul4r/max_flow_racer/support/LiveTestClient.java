package io.github.cellul4r.max_flow_racer.support;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/**
 * A browser's live connection in full-context tests (LS-6): a real STOMP
 * client on the test server's port. It keeps every ERROR frame's message and
 * notices when the server closes the connection, so tests can check
 * refusals as well as the events they hear.
 */
public final class LiveTestClient {
    public static final long WAIT_SECONDS = 5;
    private static final String SEAT_COOKIE = "mfr_seat";
    private static final String OWNER_HEADER = "X-Owner-Id";

    private static final String PROBE = "probe";

    private final String url;
    private final SimpMessageSendingOperations broker;
    private final WebSocketStompClient stomp = new WebSocketStompClient(new StandardWebSocketClient());

    /** @param broker the server's broker, used only to check that a subscription is live */
    public LiveTestClient(int port, SimpMessageSendingOperations broker) {
        this.url = "ws://localhost:" + port + "/api/live";
        this.broker = broker;
    }

    /** Opens a player page in a browser with this seat cookie. */
    public Connection asPlayer(String seatCookie) {
        return playerPage(seatCookie(seatCookie));
    }

    /** Opens a host page without a login, with the header that only a development host may send on CONNECT. */
    public Connection asHost(Object ownerId) {
        StompHeaders connect = saying("host");
        connect.add(OWNER_HEADER, String.valueOf(ownerId));
        return connect(new WebSocketHttpHeaders(), connect);
    }

    /** Opens a host page in a browser with these cookies, each written as {@code name=value}. */
    public Connection hostPage(String... cookies) {
        return connect(withCookies(cookies), saying("host"));
    }

    /** Opens a player page in a browser with these cookies, each written as {@code name=value}. */
    public Connection playerPage(String... cookies) {
        return connect(withCookies(cookies), saying("player"));
    }

    public static String seatCookie(String value) {
        return SEAT_COOKIE + "=" + value;
    }

    public static WebSocketHttpHeaders withCookies(String... cookies) {
        WebSocketHttpHeaders handshake = new WebSocketHttpHeaders();
        if (cookies.length > 0) {
            handshake.add("Cookie", String.join("; ", cookies));
        }
        return handshake;
    }

    /** What a page sends on CONNECT to say whose page it is. */
    public static StompHeaders saying(String as) {
        StompHeaders connect = new StompHeaders();
        connect.add("as", as);
        return connect;
    }

    /** Opens a connection with exactly these handshake and CONNECT headers. */
    public Connection connect(WebSocketHttpHeaders handshake, StompHeaders connect) {
        Connection connection = new Connection(broker);
        CompletableFuture<StompSession> opening = stomp.connectAsync(url, handshake, connect, connection.handler);
        try {
            connection.session = Optional.of(opening.get(WAIT_SECONDS, TimeUnit.SECONDS));
        } catch (ExecutionException refused) {
            connection.session = Optional.empty();
        } catch (InterruptedException | TimeoutException failed) {
            throw new IllegalStateException("The live connection neither opened nor failed", failed);
        }
        return connection;
    }

    /** One open (or refused) connection and what it heard. */
    public static final class Connection {
        private final BlockingQueue<String> errors = new LinkedBlockingQueue<>();
        private final CompletableFuture<Void> closed = new CompletableFuture<>();
        private final Handler handler = new Handler();
        private final SimpMessageSendingOperations broker;
        private Optional<StompSession> session = Optional.empty();

        private Connection(SimpMessageSendingOperations broker) {
            this.broker = broker;
        }

        public boolean isOpen() {
            return session.isPresent() && !closed.isDone();
        }

        /** Subscribes and returns the event bodies heard there, as JSON text. */
        public BlockingQueue<String> subscribe(String destination) {
            BlockingQueue<String> heard = new LinkedBlockingQueue<>();
            session.orElseThrow(() -> new IllegalStateException("Not connected")).subscribe(destination,
                    new StompFrameHandler() {
                        @Override
                        public Type getPayloadType(StompHeaders headers) {
                            return byte[].class;
                        }

                        @Override
                        public void handleFrame(StompHeaders headers, Object payload) {
                            heard.add(new String((byte[]) payload, StandardCharsets.UTF_8));
                        }
                    });
            return heard;
        }

        /**
         * Subscribes and waits until the subscription is live, so no event sent
         * afterwards is missed: STOMP sends no reply to SUBSCRIBE, so probes go
         * to the topic until one arrives. The probes are dropped; the queue
         * holds only what comes after.
         */
        public BlockingQueue<String> listen(String destination) throws InterruptedException {
            BlockingQueue<String> heard = subscribe(destination);
            for (int attempt = 0; attempt < 50; attempt++) {
                broker.convertAndSend(destination, PROBE);
                String first = heard.poll(100, TimeUnit.MILLISECONDS);
                if (first != null) {
                    Thread.sleep(100);
                    heard.removeIf(PROBE::equals);
                    return heard;
                }
            }
            throw new AssertionError("Nothing was heard on " + destination);
        }

        public void send(String destination, String body) {
            session.orElseThrow().send(destination, body.getBytes(StandardCharsets.UTF_8));
        }

        /** The next ERROR frame's message, waiting for it. */
        public String nextError() throws InterruptedException {
            String message = errors.poll(WAIT_SECONDS, TimeUnit.SECONDS);
            if (message == null) {
                throw new AssertionError("No ERROR frame arrived");
            }
            return message;
        }

        /** Waits until the server has closed the connection. */
        public void awaitClosed() throws Exception {
            closed.get(WAIT_SECONDS, TimeUnit.SECONDS);
        }

        public void disconnect() {
            session.filter(StompSession::isConnected).ifPresent(StompSession::disconnect);
        }

        private final class Handler extends StompSessionHandlerAdapter {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                errors.add(Optional.ofNullable(headers.getFirst("message")).orElse(""));
            }

            @Override
            public void handleException(StompSession s, StompCommand command, StompHeaders headers, byte[] payload,
                    Throwable exception) {
                closed.completeExceptionally(exception);
            }

            @Override
            public void handleTransportError(StompSession s, Throwable exception) {
                closed.complete(null);
            }
        }
    }

    /** Polls a subscription's events for one whose text contains every given piece. */
    public static String awaitEvent(BlockingQueue<String> heard, String... pieces) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (System.nanoTime() < until) {
            String event = heard.poll(100, TimeUnit.MILLISECONDS);
            if (event != null && List.of(pieces).stream().allMatch(event::contains)) {
                return event;
            }
        }
        throw new AssertionError("No event with " + List.of(pieces) + " arrived");
    }

    /** Every event heard up to and including the first one with {@code type}, in the order heard. */
    public static List<String> eventsUntil(BlockingQueue<String> heard, String type) throws InterruptedException {
        List<String> events = new ArrayList<>();
        String event;
        do {
            event = awaitEvent(heard, "\"type\"");
            events.add(event);
        } while (!event.contains(type));
        return events;
    }
}
