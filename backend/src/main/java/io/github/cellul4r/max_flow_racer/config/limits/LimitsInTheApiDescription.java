package io.github.cellul4r.max_flow_racer.config.limits;

import org.springdoc.core.customizers.OpenApiCustomizer;

import io.github.cellul4r.max_flow_racer.config.limits.Rule.Url;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;

/** Adds the answer 429 to every URL in {@link Limits}, so no controller has to know about the limits. */
final class LimitsInTheApiDescription implements OpenApiCustomizer {
    private final Limits limits;

    LimitsInTheApiDescription(Limits limits) {
        this.limits = limits;
    }

    @Override
    public void customise(OpenAPI api) {
        for (Rule rule : limits.all()) {
            for (Url url : rule.urls()) {
                PathItem path = api.getPaths().get(url.path());
                // The trip to Google and the live connection are not described: no controller answers them.
                if (path != null) {
                    var method = PathItem.HttpMethod.valueOf(url.method().name());
                    path.readOperationsMap().get(method).getResponses().addApiResponse("429", tooOften());
                }
            }
        }
    }

    private static ApiResponse tooOften() {
        return new ApiResponse()
                .description("Too often; try again after the time in Retry-After")
                .addHeaderObject("Retry-After", new Header().description("How many seconds to wait")
                        .schema(new IntegerSchema()))
                .content(new Content().addMediaType("application/json", new MediaType()
                        .schema(new Schema<>().$ref("#/components/schemas/ApiErrorResponse"))));
    }
}
