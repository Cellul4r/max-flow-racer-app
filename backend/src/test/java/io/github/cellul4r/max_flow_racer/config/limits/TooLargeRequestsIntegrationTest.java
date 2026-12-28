package io.github.cellul4r.max_flow_racer.config.limits;

import static io.github.cellul4r.max_flow_racer.support.LoggedIn.loggedInAs;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * Large requests against the real server (SEC-4). Each request here only says
 * its size and never sends the content. So whoever tries to read it waits in
 * vain, and only an answer that comes without reading arrives.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TooLargeRequestsIntegrationTest extends PostgresContainerTest {
    private static final int PATIENCE_MILLIS = 3_000;

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    /** Nobody here has a seat or a login. Spring reads a form that comes with PUT before it asks who sent it. */
    @ParameterizedTest
    @CsvSource({"POST, /api/seats/me/rounds/1/attempt/final-answer, application/json",
            "POST, /api/login, application/json",
            "PUT, /api/game-configurations/1, application/json",
            "PUT, /api/anything, application/x-www-form-urlencoded",
            "POST, /api/anything, application/x-www-form-urlencoded",
            "POST, /api/anything, multipart/form-data; boundary=x"})
    void aLargeRequestIsRefusedBeforeAnybodyReadsIt(String method, String url, String type) throws Exception {
        String answer = send(method, url, type, "Content-Length: 1000000000");

        assertTrue(answer.startsWith("HTTP/1.1 413"), answer);
        assertTrue(answer.contains("{\"message\":\"This request is too large.\"}"), answer);
    }

    /** The second one says a small size too, which doesn't count then. */
    @ParameterizedTest
    @CsvSource({"Transfer-Encoding: chunked", "'Content-Length: 20\r\nTransfer-Encoding: chunked'"})
    void aRequestThatDoesNotSayItsSizeIsRefused(String size) throws Exception {
        String answer = send("POST", "/api/login", "application/json", size);

        assertTrue(answer.startsWith("HTTP/1.1 411"), answer);
    }

    /** Our largest requests need only a few KB. In Thai every letter takes 3 bytes. */
    @Test
    void theLargestGameOfAHostStillFits() throws Exception {
        String rounds = IntStream.rangeClosed(1, 3).mapToObj(round -> """
                {"roundNumber": %d, "timeLimitMinutes": 120, "problem":
                 {"type": "PREVIEW", "requestedSeed": "-9223372036854775808", "generatorVersion": "dag-v1"}}
                """.formatted(round)).collect(Collectors.joining(","));
        String game = """
                {"title": "%s", "description": "%s", "difficulty": "HARD", "mode": "CHALLENGE",
                 "penaltiesEnabled": true, "spectatingEnabled": true, "rounds": [%s]}
                """.formatted("ก".repeat(100), "ก".repeat(500), rounds);

        mvc.perform(post("/api/game-configurations").with(loggedInAs(TestAccounts.newHost(jdbc)))
                        .contentType(MediaType.APPLICATION_JSON).content(game))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("ก".repeat(500)));

        int size = game.getBytes(StandardCharsets.UTF_8).length;
        assertTrue(size * 10 < TooLargeRequestsFilter.MOST_BYTES, "there is much more room than " + size);
        assertEquals(65_536, TooLargeRequestsFilter.MOST_BYTES);
    }

    /** Sends everything but the content, and returns the answer up to the end of its JSON. */
    private String send(String method, String url, String type, String size) throws IOException {
        try (var browser = new Socket("localhost", port)) {
            browser.setSoTimeout(PATIENCE_MILLIS);
            browser.getOutputStream().write("%s %s HTTP/1.1\r\nHost: localhost\r\nContent-Type: %s\r\n%s\r\n\r\n"
                    .formatted(method, url, type, size).getBytes(StandardCharsets.UTF_8));
            var answer = new StringBuilder();
            int next = 0;
            while (next != -1 && next != '}') {
                next = browser.getInputStream().read();
                answer.append((char) next);
            }
            return answer.toString();
        }
    }
}
