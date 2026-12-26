package io.github.cellul4r.max_flow_racer.gameplay.presentation.dto;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.NodeId;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * The final answer for the moves up to the head the client last saw: the
 * maximum flow, the nodes on the source side of a minimum cut, and the
 * original edges that cross it.
 */
public record FinalAnswerRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull UUID clientActionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull @PositiveOrZero Long expectedRevision,
        @Schema(description = "The step the answer is for; null when no move was made") @Positive Integer expectedHead,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Integer flow,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Set<@NotNull @Positive Long> sourceSide,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Set<@NotNull @Positive Long> cutEdges) {

    public SubmitFinalAnswer toCommand() {
        FinalAnswer answer = new FinalAnswer(flow,
                sourceSide.stream().map(NodeId::new).collect(Collectors.toSet()),
                cutEdges.stream().map(EdgeId::new).collect(Collectors.toSet()));
        return new SubmitFinalAnswer(new ClientActionId(clientActionId), expectedRevision,
                Optional.ofNullable(expectedHead).map(StepId::new), answer);
    }
}
