package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.broker.AbstractBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.RawLivePage;

/**
 * How many live connections there may be, and what they may send, against the
 * real server (SEC-4). Only 2 players may sit behind one address here, so 8
 * connections are the most.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.limits.players-per-address=2")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveLimitsIntegrationTest extends PostgresContainerTest {
    private static final int MOST = 8;

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SimpMessagingTemplate broker;

    @Autowired
    private AbstractBrokerMessageHandler simpleBrokerMessageHandler;

    private final List<Connection> pages = new ArrayList<>();
    private Game game;
    private String seat;
    private String channel;

    @BeforeEach
    void setUp() throws Exception {
        var steps = new LiveGameSteps(mvc, jdbc);
        game = steps.launch(1);
        seat = steps.join(game, "Alex").cookie();
        channel = LiveTopics.game(game.id());
    }

    @AfterEach
    void closeEveryPage() {
        pages.forEach(Connection::disconnect);
    }

    @Test
    void theNinthConnectionIsClosedAndTheOthersStay() throws Exception {
        // Those of the test before may need a moment until they are gone.
        await(() -> {
            pages.removeIf(page -> !page.isOpen());
            if (pages.size() < MOST) {
                openPlayerPage();
            }
            return pages.stream().filter(Connection::isOpen).count() == MOST;
        });

        assertFalse(openPlayerPage().isOpen());
        pages.removeLast();

        assertTrue(pages.stream().allMatch(Connection::isOpen));
        pages.getLast().listen(channel);
        pages.getFirst().disconnect();
        await(() -> openPlayerPage().isOpen());
    }

    /** All come in one packet, and each of them would ask the database. */
    @Test
    void aFloodClosesOnlyTheConnectionItCameFrom() throws Exception {
        Connection friend = openPlayerPage();
        friend.listen(channel);
        try (RawLivePage flood = connectedPage()) {
            StringBuilder packet = new StringBuilder();
            for (int i = 0; i < 100; i++) {
                packet.append("SUBSCRIBE\nid:%d\ndestination:%s\n\n\0".formatted(i, channel));
            }

            flood.send(packet.toString());

            assertSays("Too many messages came from this page.", flood);
            flood.awaitClosed();
        }
        // The server really forgets it: only the friend is still listening.
        await(() -> listeners() == 1);
        assertTrue(friend.isOpen());
    }

    /** Without its end the server must keep everything that has come so far. */
    @Test
    void aMessageThatNeverEndsIsRefused() throws Exception {
        try (RawLivePage endless = connectedPage()) {
            endless.send("SUBSCRIBE\nid:");
            for (int kilobytes = 0; kilobytes < 9; kilobytes += 3) {
                endless.send("1".repeat(3 * 1024));
            }

            assertSays("Live updates stopped. Reload the page to reconnect.", endless);
            endless.awaitClosed();
        }
    }

    /** One test for all of it, because it takes 10 real seconds. */
    @Test
    void whoeverDoesNotSayWhoTheyAreIsClosedAfter10SecondsAndPlayersStay() throws Exception {
        Connection player = openPlayerPage();
        Instant start = Instant.now();
        try (RawLivePage silent = RawLivePage.open(port); RawLivePage startsAMessage = RawLivePage.open(port)) {
            startsAMessage.send("C");

            assertEquals(1008, silent.awaitClosed());
            assertEquals(1008, startsAMessage.awaitClosed());
        }
        long seconds = Duration.between(start, Instant.now()).toSeconds();
        assertTrue(seconds >= 9 && seconds <= 13, "it took " + seconds + " seconds");
        player.listen(channel);
        assertTrue(player.isOpen());
    }

    private Connection openPlayerPage() {
        Connection page = new LiveTestClient(port, broker).asPlayer(seat);
        pages.add(page);
        return page;
    }

    private RawLivePage connectedPage() throws Exception {
        RawLivePage page = RawLivePage.open(port, "Cookie", LiveTestClient.seatCookie(seat));
        page.send("CONNECT\naccept-version:1.2\nheart-beat:0,0\nas:player\n\n\0");
        assertTrue(page.nextMessage().startsWith("CONNECTED"));
        return page;
    }

    private static void assertSays(String sentence, RawLivePage page) throws InterruptedException {
        String error = page.nextMessage();
        assertTrue(error.startsWith("ERROR") && error.contains("message:" + sentence), error);
    }

    private int listeners() {
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        headers.setDestination(channel);
        Message<byte[]> news = MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
        return ((SimpleBrokerMessageHandler) simpleBrokerMessageHandler).getSubscriptionRegistry()
                .findSubscriptions(news).values().stream().mapToInt(List::size).sum();
    }

    private static void await(BooleanSupplier happened) throws InterruptedException {
        for (int tries = 0; tries < 100; tries++) {
            if (happened.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("It never happened");
    }
}
