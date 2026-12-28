package io.github.cellul4r.max_flow_racer.config.limits;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.http.WebSocketHandshakeException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.RawLivePage;

/**
 * How often a live connection may be opened (SEC-4). Only a real server shows
 * which answer such a request gets, and so whether it counts. One player may
 * sit behind one address here, which makes 4 at once.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"max-flow-racer.limits.enabled=true", "max-flow-racer.limits.players-per-address=1"})
@ActiveProfiles("test")
class LiveOpeningLimitIntegrationTest extends PostgresContainerTest {
    @LocalServerPort
    private int port;

    @Test
    void openingAgainAndAgainIsStoppedAndAnotherWebsiteCannotUseUpTheNumber() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertEquals(403, refusal("Origin", "https://evil.example"));
        }

        for (int i = 0; i < 4; i++) {
            RawLivePage.open(port).close();
        }

        assertEquals(429, refusal());
    }

    private int refusal(String... headers) {
        return assertThrows(WebSocketHandshakeException.class, () -> RawLivePage.open(port, headers).close())
                .getResponse().statusCode();
    }
}
