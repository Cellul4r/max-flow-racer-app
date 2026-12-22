package io.github.cellul4r.max_flow_racer.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import java.util.stream.Collectors;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAnalysis;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAugmentation;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceFlowAnalyzer;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import jakarta.servlet.http.Cookie;

/**
 * A seated player who plays a round over HTTP the way the problem
 * generator's own solver ({@link ReferenceFlowAnalyzer}) would: it reads the
 * graph, plays each augmentation as a move with its residual values worked
 * out from the last reply, so Guided Mode checks every move, and can then
 * give the right final answer. Shared by the full-context gameplay and live
 * scoreboard tests.
 */
public final class ReferencePlayer {
    private final MockMvc mvc;

    public ReferencePlayer(MockMvc mvc) {
        this.mvc = mvc;
    }

    /** Plays every move and gives the right final answer; the reply must be VERIFIED_FINISHED. */
    public String finish(Cookie player, int roundNumber) throws Exception {
        Solved run = playEveryMove(player, roundNumber);
        return body(finalAnswer(player, roundNumber, answerBody(run.position(), run.maxFlow(), run))
                .andExpect(status().isOk()));
    }

    /** One residual edge as the API names it. */
    public record Residual(long edge, ResidualDirection direction) {
        public static Residual of(ResidualEdgeId id) {
            return new Residual(id.edgeId().value(), id.direction());
        }
    }

    /** Where the player stands: what the next action sends, and the graph they see. */
    public record Position(long revision, Integer head, Map<Residual, Integer> snapshot) {
        public static Position of(String json) {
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
    public record Solved(int maxFlow, Set<Long> sourceSide, Set<Long> cutEdges, Position position, int moves) {
    }

    /** Reads the graph, then plays each of the reference solver's augmentations as a move. */
    public Solved playEveryMove(Cookie player, int roundNumber) throws Exception {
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
    public static String moveJson(ReferenceAugmentation step, int bottleneck, Map<Residual, Integer> snapshot) {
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
    public static FlowNetwork networkOf(String json) {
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
    public static String answerBody(Position at, int flow, Solved solved) {
        return """
                {"clientActionId": "%s", "expectedRevision": %d, "expectedHead": %s,
                 "flow": %d, "sourceSide": %s, "cutEdges": %s}
                """.formatted(UUID.randomUUID(), at.revision(), at.head(), flow, solved.sourceSide(),
                solved.cutEdges());
    }

    // --- requests ---

    public static String attemptPath(int roundNumber) {
        return "/api/seats/me/rounds/%d/attempt".formatted(roundNumber);
    }

    public ResultActions attempt(Cookie player, int roundNumber) throws Exception {
        return mvc.perform(get(attemptPath(roundNumber)).cookie(player));
    }

    public ResultActions move(Cookie player, int roundNumber, Position from, String move) throws Exception {
        return send(player, roundNumber, "/moves", """
                {"clientActionId": "%s", "expectedRevision": %d, "expectedHead": %s, "move": %s}
                """.formatted(UUID.randomUUID(), from.revision(), from.head(), move));
    }

    /** Undo, Redo, or Restart, with a fresh action ID. */
    public ResultActions historyAction(Cookie player, int roundNumber, String action, long revision)
            throws Exception {
        return send(player, roundNumber, "/" + action, "{\"clientActionId\": \"%s\", \"expectedRevision\": %d}"
                .formatted(UUID.randomUUID(), revision));
    }

    public ResultActions finalAnswer(Cookie player, int roundNumber, String body) throws Exception {
        return send(player, roundNumber, "/final-answer", body);
    }

    public ResultActions send(Cookie player, int roundNumber, String action, String body) throws Exception {
        return mvc.perform(post(attemptPath(roundNumber) + action).cookie(player)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }


    private static String body(ResultActions actions) throws Exception {
        return actions.andReturn().getResponse().getContentAsString();
    }

    private static long longAt(String json, String path) {
        return number(JsonPath.read(json, path));
    }

    private static long number(Object value) {
        return ((Number) Optional.ofNullable(value).orElseThrow()).longValue();
    }
}
