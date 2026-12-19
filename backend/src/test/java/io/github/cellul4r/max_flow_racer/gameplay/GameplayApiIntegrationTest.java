package io.github.cellul4r.max_flow_racer.gameplay;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.TreeSet;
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

import io.github.cellul4r.max_flow_racer.problem.domain.generation.ReferenceAnalysis;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.ReferenceAugmentation;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.ReferenceFlowAnalyzer;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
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

        attempt(alex, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED_FINISHED"))
                .andExpect(jsonPath("$.incorrectFinalSubmissions").value(1))
                .andExpect(jsonPath("$.history", hasSize(alexRun.moves())));
        mvc.perform(get("/api/seats/me/rounds/1/results").cookie(bo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endReason").value("ALL_FINISHED"))
                .andExpect(jsonPath("$.rows", hasSize(2)))
                .andExpect(jsonPath("$.rows[*].status", everyItem(is("FINISHED"))))
                .andExpect(jsonPath("$.rows[?(@.nickname == 'Alex')].wrongFinalAnswers").value(1))
                .andExpect(jsonPath("$.rows[?(@.nickname == 'Bo')].wrongFinalAnswers").value(0));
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
                .andExpect(jsonPath("$.incorrectFinalSubmissions").value(0)));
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

    /** One residual edge as the API names it. */
    private record Residual(long edge, ResidualDirection direction) {
        static Residual of(ResidualEdgeId id) {
            return new Residual(id.edgeId().value(), id.direction());
        }
    }

    /** Where the player stands: what the next action sends, and the graph they see. */
    private record Position(long revision, Integer head, Map<Residual, Integer> snapshot) {
        static Position of(String json) {
            List<Map<String, Object>> entries = JsonPath.read(json, "$.snapshot");
            Map<Residual, Integer> snapshot = new HashMap<>();
            for (Map<String, Object> entry : entries) {
                snapshot.put(new Residual(((Number) entry.get("edge")).longValue(),
                        ResidualDirection.valueOf((String) entry.get("direction"))),
                        ((Number) entry.get("capacity")).intValue());
            }
            return new Position(longAt(json, "$.revision"), JsonPath.read(json, "$.head"), snapshot);
        }
    }

    /** Every move played: the maximum flow, a minimum cut, and where the player ended up. */
    private record Solved(int maxFlow, Set<Long> sourceSide, Set<Long> cutEdges, Position position, int moves) {
    }

    /** Reads the graph, then plays each of the reference solver's augmentations as a move. */
    private Solved playEveryMove(Cookie player, int roundNumber) throws Exception {
        String start = body(attempt(player, roundNumber).andExpect(status().isOk()));
        FlowNetwork network = networkOf(start);
        ReferenceAnalysis analysis = new ReferenceFlowAnalyzer().analyze(network);
        Position position = Position.of(start);
        for (ReferenceAugmentation step : analysis.augmentations()) {
            position = Position.of(body(move(player, roundNumber, position,
                    moveJson(step, step.bottleneck(), position.snapshot())).andExpect(status().isOk())));
        }
        Set<Long> sourceSide = reachableFromSource(network, position.snapshot());
        Set<Long> cutEdges = network.edges().stream()
                .filter(edge -> sourceSide.contains(edge.from().value()) && !sourceSide.contains(edge.to().value()))
                .map(edge -> edge.id().value())
                .collect(Collectors.toCollection(TreeSet::new));
        return new Solved(Math.toIntExact(analysis.maxFlow()), sourceSide, cutEdges, position,
                analysis.augmentationCount());
    }

    /**
     * The move a player types for {@code step}: its path, the bottleneck, and
     * for each edge on the path its capacity less the step's bottleneck, with
     * its opposite edge raised by the same amount.
     */
    private static String moveJson(ReferenceAugmentation step, int bottleneck, Map<Residual, Integer> snapshot) {
        List<String> path = new ArrayList<>();
        List<String> edits = new ArrayList<>();
        for (ResidualEdgeId id : step.path()) {
            Residual along = Residual.of(id);
            Residual opposite = Residual.of(id.opposite());
            path.add("{\"edge\": %d, \"direction\": \"%s\"}".formatted(along.edge(), along.direction()));
            edits.add(edit(along, snapshot.get(along) - step.bottleneck()));
            edits.add(edit(opposite, snapshot.get(opposite) + step.bottleneck()));
        }
        return "{\"path\": [%s], \"bottleneck\": %d, \"edits\": [%s]}"
                .formatted(String.join(", ", path), bottleneck, String.join(", ", edits));
    }

    private static String edit(Residual residual, int capacity) {
        return "{\"edge\": %d, \"direction\": \"%s\", \"capacity\": %d}"
                .formatted(residual.edge(), residual.direction(), capacity);
    }

    /** The nodes a residual edge with capacity left still reaches from the source: a minimum cut's source side. */
    private static Set<Long> reachableFromSource(FlowNetwork network, Map<Residual, Integer> snapshot) {
        Map<Long, List<Long>> next = new HashMap<>();
        for (Edge edge : network.edges()) {
            long id = edge.id().value();
            long from = edge.from().value();
            long to = edge.to().value();
            if (snapshot.get(new Residual(id, ResidualDirection.FORWARD)) > 0) {
                next.computeIfAbsent(from, node -> new ArrayList<>()).add(to);
            }
            if (snapshot.get(new Residual(id, ResidualDirection.BACKWARD)) > 0) {
                next.computeIfAbsent(to, node -> new ArrayList<>()).add(from);
            }
        }
        Set<Long> reached = new HashSet<>(Set.of(network.source().value()));
        Queue<Long> queue = new ArrayDeque<>(reached);
        while (!queue.isEmpty()) {
            for (long node : next.getOrDefault(queue.remove(), List.of())) {
                if (reached.add(node)) {
                    queue.add(node);
                }
            }
        }
        return new TreeSet<>(reached);
    }

    /** The graph the attempt read returned, as the solver takes it. */
    private static FlowNetwork networkOf(String json) {
        List<Map<String, Object>> nodes = JsonPath.read(json, "$.graph.nodes");
        List<Map<String, Object>> edges = JsonPath.read(json, "$.graph.edges");
        return new FlowNetwork(
                nodes.stream().map(node -> new NodeId(number(node.get("id")))).toList(),
                edges.stream().map(edge -> new Edge(new EdgeId(number(edge.get("id"))),
                        new NodeId(number(edge.get("from"))), new NodeId(number(edge.get("to"))),
                        Math.toIntExact(number(edge.get("capacity"))))).toList(),
                new NodeId(longAt(json, "$.graph.source")),
                new NodeId(longAt(json, "$.graph.sink")));
    }

    /** A final answer for the position, with a fresh action ID; resend the same text to retry it. */
    private static String answerBody(Position at, int flow, Solved solved) {
        return """
                {"clientActionId": "%s", "expectedRevision": %d, "expectedHead": %s,
                 "flow": %d, "sourceSide": %s, "cutEdges": %s}
                """.formatted(UUID.randomUUID(), at.revision(), at.head(), flow, solved.sourceSide(),
                solved.cutEdges());
    }

    // --- requests ---

    private static String attemptPath(int roundNumber) {
        return "/api/seats/me/rounds/%d/attempt".formatted(roundNumber);
    }

    private ResultActions attempt(Cookie player, int roundNumber) throws Exception {
        return mvc.perform(get(attemptPath(roundNumber)).cookie(player));
    }

    private ResultActions move(Cookie player, int roundNumber, Position from, String move) throws Exception {
        return send(player, roundNumber, "/moves", """
                {"clientActionId": "%s", "expectedRevision": %d, "expectedHead": %s, "move": %s}
                """.formatted(UUID.randomUUID(), from.revision(), from.head(), move));
    }

    /** Undo, Redo, or Restart, with a fresh action ID. */
    private ResultActions historyAction(Cookie player, int roundNumber, String action, long revision)
            throws Exception {
        return send(player, roundNumber, "/" + action, "{\"clientActionId\": \"%s\", \"expectedRevision\": %d}"
                .formatted(UUID.randomUUID(), revision));
    }

    private ResultActions finalAnswer(Cookie player, int roundNumber, String body) throws Exception {
        return send(player, roundNumber, "/final-answer", body);
    }

    private ResultActions send(Cookie player, int roundNumber, String action, String body) throws Exception {
        return mvc.perform(post(attemptPath(roundNumber) + action).cookie(player)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions lobby(Cookie player) throws Exception {
        return mvc.perform(get("/api/seats/me").cookie(player)).andExpect(status().isOk());
    }

    // --- the game around it ---

    private record Game(long host, long sessionId, String pin) {
    }

    /** A Guided game of {@code rounds} 5-minute rounds, launched by a host of its own. */
    private Game launchGame(int rounds) throws Exception {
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
                                { "title": "Guided race", "description": null, "difficulty": "EASY",
                                  "mode": "GUIDED", "penaltiesEnabled": false, "spectatingEnabled": false,
                                  "rounds": [ %s ] }
                                """.formatted(roundsJson)))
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
