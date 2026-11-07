package io.github.cellul4r.max_flow_racer.shared.presentation.error;

import io.swagger.v3.oas.annotations.media.Schema;

/** A field error; $ identifies the request root. */
public record FieldViolation(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String field,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String message) {
}
