package io.github.cellul4r.max_flow_racer.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class OpenApiContractTest extends PostgresContainerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void documentsSuccessfulPreviewsAndCompactErrorsWithTheirActualSchemas() throws Exception {
        String operation = "$.paths['/api/problem-previews'].post.responses";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + "['200'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/GenerateProblemPreviewResponse"))
                .andExpect(jsonPath(operation + "['400'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ApiErrorResponse"))
                .andExpect(jsonPath(operation + "['500'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ApiErrorResponse"))
                .andExpect(jsonPath("$.components.schemas.ApiErrorResponse.properties.length()").value(2))
                .andExpect(jsonPath("$.components.schemas.ApiErrorResponse.required").value(hasItem("message")))
                .andExpect(jsonPath("$.components.schemas.FieldViolation.properties.length()").value(2))
                .andExpect(jsonPath("$.components.schemas.FieldViolation.required")
                        .value(hasItems("field", "message")));
    }
}
