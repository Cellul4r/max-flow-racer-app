package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.backward;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.forward;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.AttemptJson.FinalAnswerPayload;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;

/**
 * The JSON stored in augmentation_steps.path and .edits and in
 * attempt_commands.command_payload. The format is part of the database, so
 * these tests pin its exact text; reading must also accept the same JSON as
 * PostgreSQL gives it back (keys reordered, spaces added).
 */
class AttemptJsonTest {

    @Test
    void writesAPathAsItsResidualEdgesInOrder() {
        var path = List.of(forward(1), backward(3), forward(5));
        String json = "[{\"edge\":1,\"direction\":\"FORWARD\"},{\"edge\":3,\"direction\":\"BACKWARD\"},"
                + "{\"edge\":5,\"direction\":\"FORWARD\"}]";

        assertEquals(json, AttemptJson.writePath(path));
        assertEquals(path, AttemptJson.readPath(json));
    }

    @Test
    void writesEditsWithTheCapacityExactlyAsTyped() {
        var edits = List.of(new ResidualEdit(forward(1), 0), new ResidualEdit(backward(1), 99));
        String json = "[{\"edge\":1,\"direction\":\"FORWARD\",\"capacity\":0},"
                + "{\"edge\":1,\"direction\":\"BACKWARD\",\"capacity\":99}]";

        assertEquals(json, AttemptJson.writeEdits(edits));
        assertEquals(edits, AttemptJson.readEdits(json));
        assertEquals(List.of(), AttemptJson.readEdits(AttemptJson.writeEdits(List.of())));
    }

    @Test
    void writesAMoveTargetWithNullForStart() {
        assertEquals("{\"target\":2}", AttemptJson.writeMoveTarget(Optional.of(new StepId(2))));
        assertEquals("{\"target\":null}", AttemptJson.writeMoveTarget(Optional.empty()));
        assertEquals(Optional.of(new StepId(2)), AttemptJson.readMoveTarget("{\"target\":2}"));
        assertEquals(Optional.empty(), AttemptJson.readMoveTarget("{\"target\":null}"));
    }

    @Test
    void writesAFinalAnswerWithItsSetsInOrder() {
        var answer = new FinalAnswer(4, Set.of(new NodeId(3), new NodeId(1)), Set.of(new EdgeId(5), new EdgeId(2)));
        String json = "{\"expectedHead\":2,\"maxFlow\":4,\"sourceSide\":[1,3],\"cutEdges\":[2,5]}";

        assertEquals(json, AttemptJson.writeFinalAnswer(Optional.of(new StepId(2)), answer));
        assertEquals(new FinalAnswerPayload(Optional.of(new StepId(2)), answer), AttemptJson.readFinalAnswer(json));
    }

    @Test
    void writesAFinalAnswerFromStartWithANullHead() {
        var answer = new FinalAnswer(0, Set.of(new NodeId(1)), Set.of());
        String json = AttemptJson.writeFinalAnswer(Optional.empty(), answer);

        assertEquals("{\"expectedHead\":null,\"maxFlow\":0,\"sourceSide\":[1],\"cutEdges\":[]}", json);
        assertEquals(new FinalAnswerPayload(Optional.empty(), answer), AttemptJson.readFinalAnswer(json));
    }

    /** PostgreSQL's jsonb keeps no key order or spacing. */
    @Test
    void readsTheJsonAsPostgresGivesItBack() {
        assertEquals(List.of(backward(3)), AttemptJson.readPath("[{\"direction\": \"BACKWARD\", \"edge\": 3}]"));
        assertEquals(List.of(new ResidualEdit(forward(2), 7)),
                AttemptJson.readEdits("[{\"edge\": 2, \"capacity\": 7, \"direction\": \"FORWARD\"}]"));
        assertEquals(new FinalAnswerPayload(Optional.empty(), new FinalAnswer(5, Set.of(new NodeId(1)), Set.of())),
                AttemptJson.readFinalAnswer(
                        "{\"cutEdges\": [], \"maxFlow\": 5, \"sourceSide\": [1], \"expectedHead\": null}"));
    }

    static Stream<Arguments> unreadable() {
        Function<String, Object> path = AttemptJson::readPath;
        Function<String, Object> edits = AttemptJson::readEdits;
        Function<String, Object> target = AttemptJson::readMoveTarget;
        Function<String, Object> answer = AttemptJson::readFinalAnswer;
        return Stream.of(
                Arguments.of(Named.of("path", path), "not json"),
                Arguments.of(Named.of("path", path), "{\"edge\":1,\"direction\":\"FORWARD\"}"),
                Arguments.of(Named.of("path", path), "[{\"edge\":1}]"),
                Arguments.of(Named.of("path", path), "[{\"edge\":1,\"direction\":\"SIDEWAYS\"}]"),
                Arguments.of(Named.of("path", path), "[{\"edge\":0,\"direction\":\"FORWARD\"}]"),
                Arguments.of(Named.of("path", path), "[{\"edge\":1,\"direction\":\"FORWARD\",\"extra\":1}]"),
                Arguments.of(Named.of("edits", edits), "[{\"edge\":1,\"direction\":\"FORWARD\"}]"),
                Arguments.of(Named.of("edits", edits), "[{\"edge\":1,\"direction\":\"FORWARD\",\"capacity\":null}]"),
                Arguments.of(Named.of("move target", target), "{\"target\":0}"),
                Arguments.of(Named.of("move target", target), "{}"),
                Arguments.of(Named.of("final answer", answer), "{\"expectedHead\":null,\"sourceSide\":[1],\"cutEdges\":[]}"),
                Arguments.of(Named.of("final answer", answer),
                        "{\"expectedHead\":null,\"maxFlow\":null,\"sourceSide\":[1],\"cutEdges\":[]}"),
                Arguments.of(Named.of("final answer", answer),
                        "{\"expectedHead\":null,\"maxFlow\":5,\"sourceSide\":[1,null],\"cutEdges\":[]}"));
    }

    /** Stored JSON the code never writes is a broken database, not a player error. */
    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("unreadable")
    void refusesJsonItNeverWrites(Function<String, Object> read, String json) {
        var failure = assertThrows(IllegalStateException.class, () -> read.apply(json));

        assertTrue(failure.getMessage().contains(json), failure.getMessage());
    }
}
