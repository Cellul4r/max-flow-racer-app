package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ProblemSelection;
import io.swagger.v3.oas.annotations.media.DiscriminatorMapping;
import io.swagger.v3.oas.annotations.media.Schema;

/** How a round chooses its problem. Each kind converts itself, so adding a kind needs no switch elsewhere. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = PreviewProblemRequest.class, name = "PREVIEW"),
        @JsonSubTypes.Type(value = ExistingProblemRequest.class, name = "EXISTING")
})
@Schema(oneOf = {PreviewProblemRequest.class, ExistingProblemRequest.class}, discriminatorProperty = "type",
        example = "{\"type\": \"PREVIEW\", \"requestedSeed\": \"42\", \"generatorVersion\": \"dag-v1\"}",
        discriminatorMapping = {
                @DiscriminatorMapping(value = "PREVIEW", schema = PreviewProblemRequest.class),
                @DiscriminatorMapping(value = "EXISTING", schema = ExistingProblemRequest.class)
        })
public sealed interface ProblemSelectionRequest permits PreviewProblemRequest, ExistingProblemRequest {

    ProblemSelection toSelection();
}
