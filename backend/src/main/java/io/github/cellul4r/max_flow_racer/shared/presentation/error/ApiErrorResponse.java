package io.github.cellul4r.max_flow_racer.shared.presentation.error;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

public record ApiErrorResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String message,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldViolation> errors) {

    public ApiErrorResponse(String message) {
        this(message, List.of());
    }
}
