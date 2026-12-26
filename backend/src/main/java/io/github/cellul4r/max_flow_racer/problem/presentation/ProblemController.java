package io.github.cellul4r.max_flow_racer.problem.presentation;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.cellul4r.max_flow_racer.problem.application.GetProblemUseCase;
import io.github.cellul4r.max_flow_racer.problem.dto.ProblemResponse;
import io.github.cellul4r.max_flow_racer.shared.presentation.AccountId;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * HTTP adapter for reading saved problems. It only translates the request into
 * a use-case call and the result into a response; ownership and ID rules stay
 * in {@link GetProblemUseCase}. The owner is whoever is logged in. Errors are
 * mapped by {@link ProblemExceptionHandler}.
 */
@Tag(name = "problems", description = "Generated problem previews and saved problems")
@RestController
@RequestMapping("/api/problems")
public class ProblemController {

    private final GetProblemUseCase getUseCase;

    public ProblemController(GetProblemUseCase getUseCase) {
        if (getUseCase == null) {
            throw new IllegalArgumentException("Get problem use case must not be null");
        }
        this.getUseCase = getUseCase;
    }

    @Operation(operationId = "getProblem")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The saved problem and its graph",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ProblemResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid problem ID",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Nobody is logged in",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Problem missing or owned by someone else",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    @GetMapping(path = "/{id}", produces = "application/json")
    public ProblemResponse getProblem(
            @AccountId long ownerId,
            @PathVariable long id) {
        return ProblemResponse.from(getUseCase.execute(ownerId, id));
    }
}
