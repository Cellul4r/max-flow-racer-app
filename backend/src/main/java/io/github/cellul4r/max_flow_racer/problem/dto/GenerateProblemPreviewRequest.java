package io.github.cellul4r.max_flow_racer.problem.dto;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import jakarta.validation.constraints.NotNull;

public record GenerateProblemPreviewRequest(
        @NotNull Difficulty difficulty) {
}
