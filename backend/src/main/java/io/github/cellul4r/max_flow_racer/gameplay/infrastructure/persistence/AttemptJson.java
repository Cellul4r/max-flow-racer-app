package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualDirection;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The JSON stored in augmentation_steps.path and .edits and in
 * attempt_commands.command_payload. The shapes are fixed here, in small
 * records of their own, so renaming a domain class never changes saved data,
 * and this class has its own mapper, so the web's JSON settings never do
 * either:
 *
 * <pre>
 * path                 [{"edge": 1, "direction": "FORWARD"}, ...]
 * edits                [{"edge": 1, "direction": "BACKWARD", "capacity": 2}, ...]
 * MoveToStep           {"target": 2}            (null = Start)
 * SubmitFinalAnswer    {"expectedHead": 2, "maxFlow": 4, "sourceSide": [1], "cutEdges": [1, 2]}
 * </pre>
 *
 * Sets are written in ascending order. Reading is strict: JSON this class
 * never writes (a missing or unknown key, a wrong type, an impossible ID)
 * fails with {@link IllegalStateException}, because it means a broken
 * database, not a player error.
 */
final class AttemptJson {
    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .build();

    /** A final answer's command payload: the head it was written for (empty = Start) and the answer. */
    record FinalAnswerPayload(Optional<StepId> expectedHead, FinalAnswer answer) {
    }

    private record EdgeJson(long edge, ResidualDirection direction) {
    }

    private record EditJson(long edge, ResidualDirection direction, int capacity) {
    }

    private record TargetJson(Integer target) {
    }

    private record FinalAnswerJson(Integer expectedHead, int maxFlow, long[] sourceSide, long[] cutEdges) {
    }

    private AttemptJson() {
    }

    static String writePath(List<ResidualEdgeId> path) {
        return write(path.stream().map(edge -> new EdgeJson(edge.edgeId().value(), edge.direction())).toList());
    }

    static List<ResidualEdgeId> readPath(String json) {
        return read(json, EdgeJson[].class, edges -> Arrays.stream(edges)
                .map(edge -> new ResidualEdgeId(new EdgeId(edge.edge()), edge.direction()))
                .toList());
    }

    static String writeEdits(List<ResidualEdit> edits) {
        return write(edits.stream().map(edit -> new EditJson(edit.residualEdge().edgeId().value(),
                edit.residualEdge().direction(), edit.capacity())).toList());
    }

    static List<ResidualEdit> readEdits(String json) {
        return read(json, EditJson[].class, edits -> Arrays.stream(edits)
                .map(edit -> new ResidualEdit(new ResidualEdgeId(new EdgeId(edit.edge()), edit.direction()),
                        edit.capacity()))
                .toList());
    }

    static String writeMoveTarget(Optional<StepId> target) {
        return write(new TargetJson(stepNumber(target)));
    }

    static Optional<StepId> readMoveTarget(String json) {
        return read(json, TargetJson.class, payload -> step(payload.target()));
    }

    static String writeFinalAnswer(Optional<StepId> expectedHead, FinalAnswer answer) {
        return write(new FinalAnswerJson(stepNumber(expectedHead), answer.flow(),
                sorted(answer.sourceSide().stream().mapToLong(NodeId::value).toArray()),
                sorted(answer.cutEdges().stream().mapToLong(EdgeId::value).toArray())));
    }

    static FinalAnswerPayload readFinalAnswer(String json) {
        return read(json, FinalAnswerJson.class, payload -> new FinalAnswerPayload(step(payload.expectedHead()),
                new FinalAnswer(payload.maxFlow(), ids(payload.sourceSide(), NodeId::new),
                        ids(payload.cutEdges(), EdgeId::new))));
    }

    private static String write(Object value) {
        return MAPPER.writeValueAsString(value);
    }

    /** Parses, then builds the domain values; a failure in either step means the stored JSON is broken. */
    private static <J, T> T read(String json, Class<J> shape, Function<J, T> toDomain) {
        try {
            return toDomain.apply(MAPPER.readValue(json, shape));
        } catch (RuntimeException unreadable) {
            throw new IllegalStateException("Saved JSON could not be read: " + json, unreadable);
        }
    }

    private static Integer stepNumber(Optional<StepId> step) {
        return step.map(StepId::value).orElse(null);
    }

    private static Optional<StepId> step(Integer number) {
        return Optional.ofNullable(number).map(StepId::new);
    }

    private static long[] sorted(long[] values) {
        Arrays.sort(values);
        return values;
    }

    private static <T> Set<T> ids(long[] values, LongFunction<T> id) {
        return Arrays.stream(values).mapToObj(id).collect(Collectors.toSet());
    }
}
