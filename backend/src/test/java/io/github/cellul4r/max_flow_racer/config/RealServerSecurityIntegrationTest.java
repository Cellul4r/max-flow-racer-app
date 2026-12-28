package io.github.cellul4r.max_flow_racer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.WebSocketHttpHeaders;

import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Seat;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/** What only a real server shows: the live connection, and a mistake in the address. The shortcut is off. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RealServerSecurityIntegrationTest extends PostgresContainerTest {
    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SimpMessagingTemplate broker;

    private LiveTestClient live;
    private LiveGameSteps steps;

    @BeforeEach
    void setUp() {
        live = new LiveTestClient(port, broker);
        steps = new LiveGameSteps(mvc, jdbc);
    }

    @Test
    void typingAHostsNumberOpensNoLiveConnection() throws Exception {
        Game game = steps.launch(1);
        StompHeaders connect = LiveTestClient.saying("host");
        connect.add("X-Owner-Id", String.valueOf(game.host()));

        var connection = live.connect(new WebSocketHttpHeaders(), connect);

        assertFalse(connection.isOpen());
        assertEquals("Please log in first.", connection.nextError());
    }

    @Test
    void aPlayerStaysAPlayerWhateverNumberTheySend() throws Exception {
        Seat alex = steps.join(steps.launch(1), "Alex");
        var handshake = new WebSocketHttpHeaders();
        handshake.add("Cookie", "mfr_seat=" + alex.cookie());
        var connect = new StompHeaders();
        connect.add("X-Owner-Id", "abc");

        var connection = live.connect(handshake, connect);

        assertTrue(connection.isOpen());
        connection.disconnect();
    }

    /**
     * Spring Security refuses "//" in an address, and the server then asks for
     * its error page, which passes the guard once more. A player reads about
     * that mistake and not about a login.
     */
    @Test
    void aMistakeInTheAddressKeepsItsOwnAnswer() throws Exception {
        var badAddress = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/join-codes//1")).build();

        try (HttpClient browser = HttpClient.newHttpClient()) {
            assertEquals(400, browser.send(badAddress, BodyHandlers.discarding()).statusCode());
        }
    }
}
