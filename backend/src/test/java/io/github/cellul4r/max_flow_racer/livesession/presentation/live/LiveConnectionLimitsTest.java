package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;

import io.github.cellul4r.max_flow_racer.livesession.application.live.AllowLiveSubscriptionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.IdentifyLivePlayerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.LiveViewer;
import io.github.cellul4r.max_flow_racer.support.PretendTime;

/** The door of the live connections (SEC-4), for 5 classes behind one address. Spring and the time are pretend. */
class LiveConnectionLimitsTest {
    private static final int PLAYERS = 125;
    private static final int MOST = 500;
    private static final String SCHOOL = "203.0.113.7";
    private static final Instant NOW = Instant.parse("2026-12-28T10:00:00Z");

    private final WebSocketHandler spring = mock(WebSocketHandler.class);
    private final TaskScheduler later = mock(TaskScheduler.class);
    private final Map<Instant, List<Runnable>> planned = new ConcurrentHashMap<>();
    private final LiveConnectionLimits limits = new LiveConnectionLimits(PLAYERS, later);
    private final WebSocketHandler door = limits.decorate(spring);

    @BeforeEach
    void pretendTheTime() {
        when(later.getClock()).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        when(later.schedule(any(Runnable.class), any(Instant.class))).thenAnswer(call -> {
            planned.computeIfAbsent(call.getArgument(1), at -> new ArrayList<>()).add(call.getArgument(0));
            return null;
        });
    }

    /** For half a minute the server still counts the connections that the Wi-Fi has lost. */
    @Test
    void fiveClassesLoseTheWifiAndConnectAgainAtTheSameMoment() throws Exception {
        List<WebSocketSession> before = open(PLAYERS, SCHOOL);
        List<WebSocketSession> again = open(PLAYERS, SCHOOL);

        assertEquals(2 * PLAYERS, stillOpen(before, again));
        for (WebSocketSession page : again) {
            verify(spring).afterConnectionEstablished(page);
        }
    }

    @Test
    void oneTooManyIsClosedAndTheOthersStay() throws Exception {
        List<WebSocketSession> open = open(MOST, SCHOOL);

        WebSocketSession tooMany = open(SCHOOL);

        // "Try again later". The page does so by itself.
        verify(tooMany).close(CloseStatus.SERVICE_OVERLOAD);
        assertEquals(MOST, stillOpen(open));
        assertTrue(open("198.51.100.4").isOpen(), "another address notices nothing");
    }

    @Test
    void springNeverHearsOfTheOneTooMany() throws Exception {
        open(MOST, SCHOOL);
        WebSocketSession tooMany = open(SCHOOL);

        door.handleMessage(tooMany, new TextMessage("CONNECT"));
        door.afterConnectionClosed(tooMany, CloseStatus.SERVICE_OVERLOAD);

        verify(spring, never()).afterConnectionEstablished(tooMany);
        verify(spring, never()).handleMessage(any(), any());
        verify(spring, never()).afterConnectionClosed(any(), any());
    }

    @Test
    void closingOneMakesRoomForOne() throws Exception {
        List<WebSocketSession> open = open(MOST, SCHOOL);

        door.afterConnectionClosed(open.getFirst(), CloseStatus.NORMAL);

        verify(spring).afterConnectionClosed(open.getFirst(), CloseStatus.NORMAL);
        assertTrue(open(SCHOOL).isOpen());
        assertFalse(open(SCHOOL).isOpen());
    }

    /** This page used up all its messages, and then it closes. */
    @Test
    void springCanStillSayGoodbyeForAClosedConnection() throws Exception {
        WebSocketSession page = open(SCHOOL);
        var messages = new LiveMessageLimit(new PretendTime());
        for (int i = 0; i < 30; i++) {
            messages.preSend(message(StompCommand.SUBSCRIBE, page), null);
        }
        List<Message<?>> goodbyes = new ArrayList<>();
        doAnswer(closed -> goodbyes.add(messages.preSend(message(StompCommand.DISCONNECT, page), null)))
                .when(spring).afterConnectionClosed(page, CloseStatus.NORMAL);

        door.afterConnectionClosed(page, CloseStatus.NORMAL);

        assertEquals(1, goodbyes.size());
        assertNotNull(goodbyes.getFirst());
    }

    /** Otherwise everyone who is refused would let one more in. */
    @Test
    void aRefusedOneMakesNoRoom() throws Exception {
        open(MOST, SCHOOL);

        door.afterConnectionClosed(open(SCHOOL), CloseStatus.SERVICE_OVERLOAD);

        assertFalse(open(SCHOOL).isOpen());
    }

    /** Otherwise one flood would keep a whole school out until the server starts again. */
    @Test
    void afterAFloodThereIsRoomAgain() throws Exception {
        List<WebSocketSession> open = open(MOST, SCHOOL);
        open(1_000, SCHOOL);

        door.afterConnectionClosed(open.getFirst(), CloseStatus.NORMAL);

        assertTrue(open(SCHOOL).isOpen());
    }

    /** Again and again, 8 of them want the last free place. */
    @Test
    void manyAtTheSameMomentDoNotGetPastTheNumber() throws Exception {
        open(MOST - 1, SCHOOL);
        var together = new CyclicBarrier(8);
        try (ExecutorService flood = Executors.newFixedThreadPool(8)) {
            for (int round = 0; round < 300; round++) {
                List<Callable<WebSocketSession>> pages = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    WebSocketSession page = pageFrom(SCHOOL);
                    pages.add(() -> {
                        together.await();
                        door.afterConnectionEstablished(page);
                        return page;
                    });
                }

                List<WebSocketSession> inside = new ArrayList<>();
                for (Future<WebSocketSession> page : flood.invokeAll(pages)) {
                    if (page.get().isOpen()) {
                        inside.add(page.get());
                    }
                }

                assertEquals(1, inside.size(), "round " + round);
                door.afterConnectionClosed(inside.getFirst(), CloseStatus.NORMAL);
            }
        }
    }

    /** Or the memory would keep every address that was ever here. */
    @Test
    void anAddressIsForgottenWithItsLastConnection() throws Exception {
        WebSocketSession one = open(SCHOOL);
        WebSocketSession another = open(SCHOOL);
        assertEquals(1, limits.addresses());

        door.afterConnectionClosed(one, CloseStatus.NORMAL);
        door.afterConnectionClosed(another, CloseStatus.NORMAL);

        assertEquals(0, limits.addresses());
    }

    /** Spring only notices a connection without any message, and the start of one is enough to fool it. */
    @Test
    void whoeverDoesNotSayWhoTheyAreIsClosedAfter10Seconds() throws Exception {
        WebSocketSession silent = open(SCHOOL);
        WebSocketSession startsAMessage = open(SCHOOL);
        door.handleMessage(startsAMessage, new TextMessage("C"));
        assertEquals(List.of(NOW.plus(Duration.ofSeconds(10))), List.copyOf(planned.keySet()));

        tenSecondsLater();

        verify(silent).close(CloseStatus.POLICY_VIOLATION);
        verify(startsAMessage).close(CloseStatus.POLICY_VIOLATION);
    }

    @Test
    void whoeverSaidWhoTheyAreStays() throws Exception {
        WebSocketSession player = open(SCHOOL);
        WebSocketSession host = open(SCHOOL);
        player.getAttributes().put(LiveHandshakeInterceptor.SEAT_TOKEN, "seat");
        host.getAttributes().put(LiveHandshakeInterceptor.HOST_LOGIN, new HostLogin(12, "login-1"));
        connect(player, "player");
        connect(host, "host");

        tenSecondsLater();

        assertEquals(2, stillOpen(List.of(player, host)));
    }

    @Test
    void aConnectionThatIsAlreadyClosedIsLeftAlone() throws Exception {
        WebSocketSession gone = open(SCHOOL);
        gone.close(CloseStatus.NORMAL);
        door.afterConnectionClosed(gone, CloseStatus.NORMAL);

        tenSecondsLater();

        verify(gone, never()).close(CloseStatus.POLICY_VIOLATION);
    }

    private void tenSecondsLater() {
        planned.getOrDefault(NOW.plus(Duration.ofSeconds(10)), List.of()).forEach(Runnable::run);
    }

    /** What the page's first message does on its way to Spring's broker. */
    private static void connect(WebSocketSession page, String as) {
        IdentifyLivePlayerUseCase identify = mock(IdentifyLivePlayerUseCase.class);
        when(identify.execute(Optional.of("seat"))).thenReturn(Optional.of(new LiveViewer.Player(7, 3)));
        StompHeaderAccessor frame = StompHeaderAccessor.create(StompCommand.CONNECT);
        frame.addNativeHeader("as", as);
        frame.setSessionAttributes(page.getAttributes());
        frame.setLeaveMutable(true);
        new LiveAccessInterceptor(identify, mock(AllowLiveSubscriptionUseCase.class))
                .preSend(MessageBuilder.createMessage(new byte[0], frame.getMessageHeaders()), null);
    }

    private static Message<byte[]> message(StompCommand command, WebSocketSession page) {
        StompHeaderAccessor headers = StompHeaderAccessor.create(command);
        headers.setSessionAttributes(page.getAttributes());
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }

    private List<WebSocketSession> open(int pages, String address) throws Exception {
        List<WebSocketSession> open = new ArrayList<>();
        for (int i = 0; i < pages; i++) {
            open.add(open(address));
        }
        return open;
    }

    private WebSocketSession open(String address) throws Exception {
        WebSocketSession page = pageFrom(address);
        door.afterConnectionEstablished(page);
        return page;
    }

    private static WebSocketSession pageFrom(String address) throws Exception {
        WebSocketSession page = mock(WebSocketSession.class);
        Map<String, Object> attributes = new ConcurrentHashMap<>(Map.of(LiveHandshakeInterceptor.ADDRESS, address));
        when(page.getAttributes()).thenReturn(attributes);
        when(page.isOpen()).thenReturn(true);
        doAnswer(closing -> when(page.isOpen()).thenReturn(false)).when(page).close(any());
        return page;
    }

    @SafeVarargs
    private static long stillOpen(List<WebSocketSession>... pages) {
        return Stream.of(pages).flatMap(List::stream).filter(WebSocketSession::isOpen).count();
    }
}
