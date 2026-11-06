package io.github.cellul4r.max_flow_racer.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {

    @Bean
    public OpenAPI applicationOpenApi() {
        return new OpenAPI().info(new Info()
                .title("MaxFlow Racer API")
                .version("0.0.1")
                .description("HTTP API for MaxFlow Racer. WebSocket events are defined separately."));
    }
}
