package io.github.cellul4r.max_flow_racer.gameplay.domain;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.newId;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.perform;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts.submitAll;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayedAttempts;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.AttemptCommand;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryActionRejectedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.MoveStage;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.Edge;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The rules as examples in {@code gameplay/rule-examples.json}. The frontend's
 * playground checks moves in the browser with its own copy of the rules and
 * reads the same file (src/features/gameplay/rules), so a rule or sentence changed on
 * one side only fails a test.
 */
class RuleExamplesTest {
    private static final JsonNode EXAMPLES = read();

    @ParameterizedTest
    @MethodSource
    void moveExamples(JsonNode example) {
        PlayerAttempt attempt = attempt(example.get("mode"));
        submitAll(attempt, namedMoves(example.get("after")));
        AttemptCommand submit = submit(attempt, move(example.get("move")));

        JsonNode problem = example.get("problem");
        if (problem.isNull()) {
            assertDoesNotThrow(() -> perform(attempt, submit));
        } else if (problem.has("malformed")) {
            var refused = assertThrows(InvalidMoveException.class, () -> perform(attempt, submit));
            assertEquals(problem.get("message").asString(), refused.getMessage());
        } else {
            var refused = assertThrows(IncorrectMoveException.class, () -> perform(attempt, submit));
            assertEquals(new IncorrectMove(MoveStage.valueOf(problem.get("step").asString()),
                    Optional.ofNullable(problem.get("edge")).map(RuleExamplesTest::residualEdge),
                    problem.get("message").asString()), refused.incorrectMove());
        }
    }

    @ParameterizedTest
    @MethodSource
    void finalAnswers(JsonNode example) {
        JsonNode answer = example.get("answer");
        FinalAnswer finalAnswer = new FinalAnswer(answer.get("flow").asInt(),
                all(answer.get("sourceSide")).map(id -> new NodeId(id.asLong())).collect(Collectors.toSet()),
                all(answer.get("cutEdges")).map(id -> new EdgeId(id.asLong())).collect(Collectors.toSet()));

        Optional<FinalAnswerFailure> failure = PlayedAttempts.CHECKER.check(network(),
                List.of(namedMoves(example.get("moves"))), finalAnswer);

        assertEquals(text(example.get("failure")), failure.map(FinalAnswerFailure::name));
        assertEquals(text(example.get("message")), failure.map(FinalAnswerFailure::message));
    }

    @ParameterizedTest
    @MethodSource
    void histories(JsonNode example) {
        PlayerAttempt attempt = attempt(example.get("mode"));
        List<JsonNode> actions = all(example.get("actions")).toList();
        actions.subList(0, actions.size() - 1).forEach(action -> perform(attempt, historyCommand(attempt, action)));

        AttemptCommand last = historyCommand(attempt, actions.getLast());
        text(example.get("refused")).ifPresentOrElse(
                message -> assertEquals(message,
                        assertThrows(HistoryActionRejectedException.class, () -> perform(attempt, last)).getMessage()),
                () -> perform(attempt, last));

        Optional<StepId> head = step(example.get("head"));
        List<StepId> line = all(example.get("line")).map(step -> step(step).orElseThrow()).toList();
        assertAll(
                () -> assertEquals(head, attempt.head()),
                () -> assertEquals(line, attempt.visibleHistory().stream().map(entry -> entry.step()).toList()),
                () -> all(example.path("capacities")).forEach(capacity -> assertEquals(capacity.get("capacity").asInt(),
                        attempt.currentSnapshot().capacityOf(residualEdge(capacity)), capacity::toString)));
    }

    static Stream<Named<JsonNode>> moveExamples() {
        return named("moveExamples");
    }

    static Stream<Named<JsonNode>> finalAnswers() {
        return named("finalAnswers");
    }

    static Stream<Named<JsonNode>> histories() {
        return named("histories");
    }

    private static Stream<Named<JsonNode>> named(String group) {
        return all(EXAMPLES.get(group)).map(example -> Named.of(example.get("name").asString(), example));
    }

    private static AttemptCommand historyCommand(PlayerAttempt attempt, JsonNode action) {
        if (action.has("submit")) {
            return submit(attempt, namedMove(action.get("submit")));
        }
        if (action.has("goTo")) {
            return new MoveToStep(newId(), attempt.revision(), step(action.get("goTo")));
        }
        return switch (action.asString()) {
            case "undo" -> new UndoAugmentation(newId(), attempt.revision());
            case "redo" -> new RedoAugmentation(newId(), attempt.revision());
            case "restart" -> new RestartAttempt(newId(), attempt.revision());
            default -> throw new IllegalArgumentException("Unknown action: " + action);
        };
    }

    private static AttemptCommand submit(PlayerAttempt attempt, AugmentationMove move) {
        return new SubmitAugmentation(newId(), attempt.revision(), attempt.head(), move);
    }

    private static PlayerAttempt attempt(JsonNode mode) {
        return PlayerAttempt.start(network(), GameMode.valueOf(mode.asString()));
    }

    private static FlowNetwork network() {
        JsonNode graph = EXAMPLES.get("graph");
        return new FlowNetwork(
                all(graph.get("nodes")).map(node -> new NodeId(node.get("id").asLong())).toList(),
                all(graph.get("edges")).map(edge -> new Edge(new EdgeId(edge.get("id").asLong()),
                        new NodeId(edge.get("from").asLong()), new NodeId(edge.get("to").asLong()),
                        edge.get("capacity").asInt())).toList(),
                new NodeId(graph.get("source").asLong()),
                new NodeId(graph.get("sink").asLong()));
    }

    private static AugmentationMove[] namedMoves(JsonNode names) {
        return all(names).map(RuleExamplesTest::namedMove).toArray(AugmentationMove[]::new);
    }

    private static AugmentationMove namedMove(JsonNode name) {
        return move(EXAMPLES.get("moves").get(name.asString()));
    }

    private static AugmentationMove move(JsonNode move) {
        return new AugmentationMove(
                all(move.get("path")).map(RuleExamplesTest::residualEdge).toList(),
                move.get("bottleneck").asInt(),
                all(move.get("edits")).map(edit -> new ResidualEdit(residualEdge(edit), edit.get("capacity").asInt()))
                        .toList());
    }

    private static ResidualEdgeId residualEdge(JsonNode id) {
        return new ResidualEdgeId(new EdgeId(id.get("edge").asLong()),
                ResidualDirection.valueOf(id.get("direction").asString()));
    }

    private static Optional<StepId> step(JsonNode number) {
        return number.isNull() ? Optional.empty() : Optional.of(new StepId(number.asInt()));
    }

    private static Optional<String> text(JsonNode value) {
        return value.isNull() ? Optional.empty() : Optional.of(value.asString());
    }

    private static Stream<JsonNode> all(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false);
    }

    private static JsonNode read() {
        try (InputStream file = RuleExamplesTest.class.getResourceAsStream("/gameplay/rule-examples.json")) {
            return JsonMapper.builder().build().readTree(file);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read the rule examples", exception);
        }
    }
}
