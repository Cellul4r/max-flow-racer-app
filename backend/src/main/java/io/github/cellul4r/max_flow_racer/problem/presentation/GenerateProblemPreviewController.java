package io.github.cellul4r.max_flow_racer.problem.presentation;

import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.problem.application.GenerateProblemPreviewUseCase;
import io.github.cellul4r.max_flow_racer.problem.dto.GenerateProblemPreviewRequest;
import io.github.cellul4r.max_flow_racer.problem.dto.GenerateProblemPreviewResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;

@Tag(name = "problems", description = "Generated problem previews and saved problems")
@RestController
@RequestMapping("/api/problem-previews")
public class GenerateProblemPreviewController {

    private final GenerateProblemPreviewUseCase useCase;

    public GenerateProblemPreviewController(GenerateProblemPreviewUseCase useCase) {
        if (useCase == null) {
            throw new IllegalArgumentException("Generate Problem PreviewUse case must not be null");
        }
        this.useCase = useCase;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Generated problem preview",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = GenerateProblemPreviewResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @PostMapping(consumes = "application/json", produces = "application/json")
    public GenerateProblemPreviewResponse generateProblemPreview(
            @Valid @RequestBody GenerateProblemPreviewRequest request) {
        var result = useCase.execute(request.difficulty());

        return GenerateProblemPreviewResponse.from(result);
    }
}
