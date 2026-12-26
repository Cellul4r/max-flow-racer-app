package io.github.cellul4r.max_flow_racer.gameplay;

import static io.github.cellul4r.max_flow_racer.support.ReferencePlayer.answerBody;
import static io.github.cellul4r.max_flow_racer.support.ReferencePlayer.attemptPath;
import static io.github.cellul4r.max_flow_racer.support.ReferencePlayer.moveJson;
import static io.github.cellul4r.max_flow_racer.support.ReferencePlayer.networkOf;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAugmentation;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceFlowAnalyzer;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.ReferencePlayer;
import io.github.cellul4r.max_flow_racer.support.ReferencePlayer.Position;
import io.github.cellul4r.max_flow_racer.support.ReferencePlayer.Solved;

import jakarta.servlet.http.Cookie;

/**
 * Playing a round for real: HTTP, every use case, the JPA adapters and
 * Postgres, with nothing stubbed. Each test launches its own Guided game
 * through the API, players join with the PIN, and the host starts the round;
 * cookies are carried by hand, as a browser would. The 5-second countdown is
 * skipped by moving the round's times back with SQL.
 *
 * <p>Players play like a browser: they read the graph from their attempt,
 * and the problem generator's own solver ({@link ReferenceFlowAnalyzer})
 * picks the augmenting paths. Each move's residual values are worked out from
 * the last reply's graph, as a player would type them, so Guided Mode's
 * move-by-move check really runs.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GameplayApiIntegrationTest extends PostgresContainerTest {

    private static final String OWNER_HEADER = "X-Owner-Id";
    private static final String SEAT_COOKIE = "mfr_seat";
    private static final AtomicLong HOSTS = new AtomicLong(960_000);
    private static final String NOT_IN_GAME = "You're not in this game. Enter the game PIN to join.";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    /**
     * FR-044, NFR-012: two players race to a verified finish, and the round
     * ends by itself once both have; a player removed in the lobby neither
     * plays nor holds the round open. Afterwards a retried winning answer
     * gets its recorded verdict, while a new action is refused.
     */
    @Test
    void twoPlayersRaceToAVerifiedFinishAndTheRoundEndsOnceBothHave() throws Exception {
        Game game = launchGame(2);
        Cookie alex = seatCookie(join(game.pin(), "Alex").andReturn());
        Cookie bo = seatCookie(join(game.pin(), "Bo").andReturn());
        MvcResult cyJoined = join(game.pin(), "Cy").andReturn();
        Cookie cy = seatCookie(cyJoined);
        mvc.perform(delete("/api/sessions/%d/players/%d".formatted(game.sessionId(), longAt(cyJoined, "$.playerId")))
                        .header(OWNER_HEADER, game.host()))
                .andExpect(status().isNoContent());
        startRound(game, 1).andExpect(status().isOk());
        skipTheCountdown(game, 1);

        attempt(cy, 1).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value(NOT_IN_GAME));
        historyAction(cy, 1, "undo", 0).andExpect(status().isUnauthorized());

        String start = body(attempt(alex, 1).andExpect(status().isOk()));
        Position begin = Position.of(start);
        ReferenceAugmentation first = new ReferenceFlowAnalyzer().analyze(networkOf(start)).augmentations().get(0);
        move(alex, 1, begin, moveJson(first, first.bottleneck() + 1, begin.snapshot()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("move.bottleneck"));

        Solved alexRun = playEveryMove(alex, 1);
        assertEquals(alexRun.moves(), alexRun.position().revision(), "the wrong move saved nothing");
        Position undone = Position.of(body(historyAction(alex, 1, "undo", alexRun.position().revision())
                .andExpect(status().isOk())));
        assertEquals(alexRun.position().revision() + 1, undone.revision());
        assertEquals(alexRun.moves() == 1 ? null : alexRun.moves() - 1, undone.head());
        Position redone = Position.of(body(historyAction(alex, 1, "redo", undone.revision())
                .andExpect(status().isOk())));
        assertEquals(undone.revision() + 1, redone.revision());
        assertEquals(alexRun.position().head(), redone.head());
        assertEquals(alexRun.position().snapshot(), redone.snapshot());

        String wrong = body(finalAnswer(alex, 1, answerBody(redone, alexRun.maxFlow() - 1, alexRun))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLVING"))
                .andExpect(jsonPath("$.failure").value("FLOW"))
                .andExpect(jsonPath("$.message").value("The flow is not maximum.")));
        Position afterWrong = new Position(longAt(wrong, "$.revision"), redone.head(), redone.snapshot());
        finalAnswer(alex, 1, answerBody(afterWrong, alexRun.maxFlow(), alexRun))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED_FINISHED"))
                .andExpect(jsonPath("$.failure").isEmpty());

        lobby(bo).andExpect(jsonPath("$.state").value("IN_ROUND"))
                .andExpect(jsonPath("$.rounds[0].state").value("ACTIVE"));

        Solved boRun = playEveryMove(bo, 1);
        String winning = answerBody(boRun.position(), boRun.maxFlow(), boRun);
        String verdict = body(finalAnswer(bo, 1, winning)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED_FINISHED")));

        lobby(bo).andExpect(jsonPath("$.state").value("BETWEEN_ROUNDS"))
                .andExpect(jsonPath("$.rounds[0].state").value("ENDED"))
                .andExpect(jsonPath("$.rounds[0].endReason").value("ALL_FINISHED"));
        assertEquals(verdict, body(finalAnswer(bo, 1, winning).andExpect(status().isOk())),
                "a retry after the round ended gets the verdict it was given");
        historyAction(alex, 1, "undo", afterWrong.revision() + 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This round has ended."));

        String reloaded = body(attempt(alex, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED_FINISHED"))
                .andExpect(jsonPath("$.incorrectFinalSubmissions").value(1))
                .andExpect(jsonPath("$.penaltiesEnabled").value(false))
                .andExpect(jsonPath("$.history", hasSize(alexRun.moves()))));
        String results = body(mvc.perform(get("/api/seats/me/rounds/1/results").cookie(bo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endReason").value("ALL_FINISHED"))
                .andExpect(jsonPath("$.rows", hasSize(2)))
                .andExpect(jsonPath("$.rows[*].status", everyItem(is("FINISHED"))))
                .andExpect(jsonPath("$.rows[?(@.nickname == 'Alex')].wrongFinalAnswers").value(1))
                .andExpect(jsonPath("$.rows[?(@.nickname == 'Bo')].wrongFinalAnswers").value(0)));
        Duration alexTime = Duration.between(Instant.parse(JsonPath.read(body(lobby(alex)), "$.rounds[0].startedAt")),
                Instant.parse(JsonPath.read(reloaded, "$.finishedAt")));
        assertEquals(List.of(alexTime.toMillis()),
                JsonPath.<List<Number>>read(results, "$.rows[?(@.nickname == 'Alex')].timeTakenMillis").stream()
                        .map(Number::longValue).toList(),
                "'You finished!' shows the same time as the results page");
    }

    /**
     * WEB-7g: in a Challenge game with penalties a reload says so and counts
     * the wrong final answer (FR-078, FR-083), but neither the attempt nor its
     * moves say that the recorded move was wrong (FR-075).
     */
    @Test
    void aChallengePlayerLearnsAboutPenaltiesButNotAboutAWrongMove() throws Exception {
        Game game = launchGame(1, "CHALLENGE", true);
        Cookie alex = seatCookie(join(game.pin(), "Alex").andReturn());
        startRound(game, 1).andExpect(status().isOk());
        skipTheCountdown(game, 1);
        String start = body(attempt(alex, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.penaltiesEnabled").value(true))
                .andExpect(jsonPath("$.finishedAt").isEmpty()));
        FlowNetwork network = networkOf(start);
        ReferenceAugmentation first = new ReferenceFlowAnalyzer().analyze(network).augmentations().get(0);

        Position wrongMove = Position.of(body(move(alex, 1, Position.of(start),
                moveJson(first, first.bottleneck() + 1, Position.of(start).snapshot())).andExpect(status().isOk())));
        Set<Long> cut = network.edges().stream().filter(edge -> edge.from().equals(network.source()))
                .map(edge -> edge.id().value()).collect(Collectors.toSet());
        finalAnswer(alex, 1, answerBody(wrongMove, 1,
                new Solved(1, Set.of(network.source().value()), cut, wrongMove, 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLVING"));

        Map<String, Object> reloaded = JsonPath.read(body(attempt(alex, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLVING"))
                .andExpect(jsonPath("$.incorrectFinalSubmissions").value(1))
                .andExpect(jsonPath("$.penaltiesEnabled").value(true))
                .andExpect(jsonPath("$.finishedAt").isEmpty())
                .andExpect(jsonPath("$.history", hasSize(1)))), "$");
        assertEquals(JsonPath.<Map<String, Object>>read(start, "$").keySet(), reloaded.keySet(),
                "the same fields before and after a wrong move");
        assertEquals(Set.of("number", "step", "move", "current", "undone"),
                JsonPath.<Map<String, Object>>read(reloaded, "$.history[0]").keySet());
    }

    /**
     * Only a seated player sees their own round, by a number their game has,
     * and nobody sees its graph before the countdown is over. Reading it
     * stores nothing.
     */
    @Test
    void theGraphStaysHiddenUntilTheRoundStartsAndOnlyASeatedPlayerSeesTheirRound() throws Exception {
        Game game = launchGame(2);
        MvcResult alexJoined = join(game.pin(), "Alex").andReturn();
        Cookie alex = seatCookie(alexJoined);

        mvc.perform(get(attemptPath(1)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(NOT_IN_GAME));
        mvc.perform(post(attemptPath(1) + "/undo").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientActionId\": \"%s\", \"expectedRevision\": 0}".formatted(UUID.randomUUID())))
                .andExpect(status().isUnauthorized());
        attempt(alex, 0).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Round number must be positive"));
        attempt(alex, 3).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("This game has no round with that number."));
        attempt(alex, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This round hasn't started yet."));

        startRound(game, 1).andExpect(status().isOk());
        attempt(alex, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This round hasn't started yet."));

        skipTheCountdown(game, 1);
        String start = body(attempt(alex, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.status").value("SOLVING"))
                .andExpect(jsonPath("$.mode").value("GUIDED"))
                .andExpect(jsonPath("$.head").isEmpty())
                .andExpect(jsonPath("$.history", hasSize(0)))
                .andExpect(jsonPath("$.incorrectFinalSubmissions").value(0))
                .andExpect(jsonPath("$.finishedAt").isEmpty())
                .andExpect(jsonPath("$.penaltiesEnabled").value(false)));
        FlowNetwork network = networkOf(start);
        assertEquals(List.of("S"), JsonPath.read(start, "$.graph.nodes[?(@.id == %d)].label"
                .formatted(network.source().value())));
        assertEquals(List.of("T"), JsonPath.read(start, "$.graph.nodes[?(@.id == %d)].label"
                .formatted(network.sink().value())));
        assertEquals(2 * network.edges().size(), Position.of(start).snapshot().size(),
                "a forward and a backward edge for every edge");
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM player_attempts WHERE participant_id = ?",
                Integer.class, longAt(alexJoined, "$.playerId")), "reading starts nothing in storage");
    }

    // --- playing like a browser ---

    private ResultActions attempt(Cookie player, int roundNumber) throws Exception {
        return solver().attempt(player, roundNumber);
    }

    private ResultActions move(Cookie player, int roundNumber, Position from, String move) throws Exception {
        return solver().move(player, roundNumber, from, move);
    }

    private ResultActions historyAction(Cookie player, int roundNumber, String action, long revision)
            throws Exception {
        return solver().historyAction(player, roundNumber, action, revision);
    }

    private ResultActions finalAnswer(Cookie player, int roundNumber, String body) throws Exception {
        return solver().finalAnswer(player, roundNumber, body);
    }

    private Solved playEveryMove(Cookie player, int roundNumber) throws Exception {
        return solver().playEveryMove(player, roundNumber);
    }

    private ReferencePlayer solver() {
        return new ReferencePlayer(mvc);
    }

    private ResultActions lobby(Cookie player) throws Exception {
        return mvc.perform(get("/api/seats/me").cookie(player)).andExpect(status().isOk());
    }

    // --- the game around it ---

    private record Game(long host, long sessionId, String pin) {
    }

    /** A Guided game of {@code rounds} 5-minute rounds, launched by a host of its own. */
    private Game launchGame(int rounds) throws Exception {
        return launchGame(rounds, "GUIDED", false);
    }

    private Game launchGame(int rounds, String mode, boolean penalties) throws Exception {
        long host = HOSTS.incrementAndGet();
        String roundsJson = IntStream.rangeClosed(1, rounds)
                .mapToObj(n -> """
                        { "roundNumber": %d, "timeLimitMinutes": 5, "problem":
                          { "type": "PREVIEW", "requestedSeed": "%d", "generatorVersion": "dag-v1" } }"""
                        .formatted(n, 20 + n))
                .collect(Collectors.joining(", "));
        MvcResult configuration = mvc.perform(post("/api/game-configurations").header(OWNER_HEADER, host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Friday race", "description": null, "difficulty": "EASY",
                                  "mode": "%s", "penaltiesEnabled": %b, "spectatingEnabled": false,
                                  "rounds": [ %s ] }
                                """.formatted(mode, penalties, roundsJson)))
                .andExpect(status().isCreated())
                .andReturn();
        MvcResult session = mvc.perform(post("/api/sessions").header(OWNER_HEADER, host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"configurationId\": %d }".formatted(longAt(configuration, "$.id"))))
                .andExpect(status().isCreated())
                .andReturn();
        return new Game(host, longAt(session, "$.id"), JsonPath.read(session.getResponse().getContentAsString(),
                "$.joinCode"));
    }

    private ResultActions join(String pin, String nickname) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/seats").contentType(MediaType.APPLICATION_JSON)
                .content("{\"joinCode\": \"%s\", \"nickname\": \"%s\"}".formatted(pin, nickname));
        return mvc.perform(request).andExpect(status().isCreated());
    }

    private ResultActions startRound(Game game, int roundNumber) throws Exception {
        return mvc.perform(post("/api/sessions/%d/rounds/%d/start".formatted(game.sessionId(), roundNumber))
                .header(OWNER_HEADER, game.host()));
    }

    /** As if the host had started the round 6 seconds ago: the countdown is over and the round is open. */
    private void skipTheCountdown(Game game, int roundNumber) {
        jdbc.update("""
                UPDATE session_rounds
                SET countdown_started_at = countdown_started_at - INTERVAL '6 seconds',
                    started_at = started_at - INTERVAL '6 seconds',
                    deadline_at = deadline_at - INTERVAL '6 seconds'
                WHERE session_id = ? AND round_number = ?
                """, game.sessionId(), roundNumber);
    }

    /** The seat cookie the response set, as the browser would keep it. */
    private static Cookie seatCookie(MvcResult result) {
        String header = result.getResponse().getHeader("Set-Cookie");
        String value = header.substring((SEAT_COOKIE + "=").length(), header.indexOf(';'));
        return new Cookie(SEAT_COOKIE, value);
    }

    private static String body(ResultActions actions) throws Exception {
        return actions.andReturn().getResponse().getContentAsString();
    }

    private static long longAt(MvcResult result, String path) throws Exception {
        return longAt(result.getResponse().getContentAsString(), path);
    }

    private static long longAt(String json, String path) {
        return number(JsonPath.read(json, path));
    }

    private static long number(Object value) {
        return ((Number) Optional.ofNullable(value).orElseThrow()).longValue();
    }
}
