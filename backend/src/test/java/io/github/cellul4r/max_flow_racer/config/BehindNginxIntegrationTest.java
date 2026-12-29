package io.github.cellul4r.max_flow_racer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.WebSocketHttpHeaders;

import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Seat;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/**
 * The server with the settings of our real one (the "production" profile),
 * where every request comes from nginx, which says in its headers who the
 * visitor is and which address the browser shows (SEC-4a). nginx itself is not
 * part of this test: deploy/nginx/site.conf.template replaces every such
 * header that a visitor sends, and docs/deploy/costs-and-limits.md says how
 * that was tried.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {"max-flow-racer.limits.enabled=true",
        "PLAYERS_PER_ADDRESS=" + BehindNginxIntegrationTest.WRONG_PINS_FOR_ONE_VISITOR})
@AutoConfigureMockMvc
@ActiveProfiles({"test", "production"})
class BehindNginxIntegrationTest extends PostgresContainerTest {
    static final int WRONG_PINS_FOR_ONE_VISITOR = 5;
    private static final String SITE = "maxflow.example";

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SimpMessagingTemplate broker;

    private String unusedPin;

    @BeforeEach
    void findAnUnusedPin() {
        unusedPin = jdbc.queryForObject("""
                SELECT lpad(pin::text, 6, '0') FROM generate_series(0, 9999) AS pin
                WHERE lpad(pin::text, 6, '0') NOT IN (SELECT join_code FROM game_sessions)
                ORDER BY pin LIMIT 1
                """, String.class);
    }

    @Test
    void twoVisitorsBehindNginxCountAsTwo() throws Exception {
        guessUntilStopped("203.0.113.7", "203.0.113.7");

        assertEquals(404, guessFrom("203.0.113.8"));
    }

    /** Otherwise one phone gets around every limit, because its network gives it billions of addresses. */
    @Test
    void oneIpv6NetworkBehindNginxCountsAsOne() throws Exception {
        guessUntilStopped("2001:db8:1:2::1", "2001:db8:1:2:ffff::9");

        assertEquals(404, guessFrom("2001:db8:1:3::1"));
    }

    /**
     * The browser shows https://, but nginx talks to us over plain HTTP. Spring
     * compares the two and would think that another website is calling.
     */
    @Test
    void thePagesMayOpenTheirLiveConnection() throws Exception {
        var steps = new LiveGameSteps(mvc, jdbc);
        Seat alex = steps.join(steps.launch(1), "Alex");
        var live = new LiveTestClient(port, broker);

        var ours = live.connect(handshake(alex, "https://" + SITE), LiveTestClient.saying("player"));
        var another = live.connect(handshake(alex, "https://evil.example"), LiveTestClient.saying("player"));

        assertTrue(ours.isOpen());
        assertFalse(another.isOpen());
        ours.disconnect();
    }

    private static WebSocketHttpHeaders handshake(Seat seat, String page) {
        WebSocketHttpHeaders handshake = LiveTestClient.withCookies(LiveTestClient.seatCookie(seat.cookie()));
        handshake.setOrigin(page);
        handshake.add("X-Forwarded-For", "203.0.113.20");
        handshake.add("X-Forwarded-Proto", "https");
        handshake.add("X-Forwarded-Host", SITE);
        return handshake;
    }

    private void guessUntilStopped(String address, String lastGuessFrom) throws Exception {
        for (int guess = 0; guess < WRONG_PINS_FOR_ONE_VISITOR; guess++) {
            assertEquals(404, guessFrom(address));
        }
        assertEquals(429, guessFrom(lastGuessFrom));
    }

    private int guessFrom(String address) throws IOException, InterruptedException {
        var guess = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/join-codes/" + unusedPin))
                .header("X-Forwarded-For", address).build();
        try (HttpClient nginx = HttpClient.newHttpClient()) {
            return nginx.send(guess, BodyHandlers.discarding()).statusCode();
        }
    }
}
