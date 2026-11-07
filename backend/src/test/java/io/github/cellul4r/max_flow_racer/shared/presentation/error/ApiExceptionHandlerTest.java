package io.github.cellul4r.max_flow_racer.shared.presentation.error;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ApiExceptionHandlerTest.FixtureController.class)
@Import({ApiExceptionHandler.class, ApiExceptionHandlerTest.FixtureController.class})
class ApiExceptionHandlerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void derivesAllowedValuesFromAnotherEnumAndIncludesTheNestedArrayPath() throws Exception {
        mvc.perform(post("/error-handler-fixture/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"format\":\"XML\",\"label\":\"example\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("items[0].format"))
                .andExpect(jsonPath("$.errors[0].message").value("Must be one of: JSON, TEXT."));
    }

    @Test
    void includesAllValidationErrorsWithTheirNestedPaths() throws Exception {
        mvc.perform(post("/error-handler-fixture/items").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[?(@.field == 'items[0].format')].message")
                        .value(hasItem("Format is required.")))
                .andExpect(jsonPath("$.errors[?(@.field == 'items[0].label')].message")
                        .value(hasItem("Label is required.")));
    }

    @Test
    void identifiesAnInvalidRootEnumWithoutInventingAFieldName() throws Exception {
        mvc.perform(post("/error-handler-fixture/format").contentType(MediaType.APPLICATION_JSON)
                        .content("\"XML\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("$"))
                .andExpect(jsonPath("$.errors[0].message").value("Must be one of: JSON, TEXT."));
    }

    enum Format {
        JSON, TEXT
    }

    record Item(@NotNull(message = "Format is required.") Format format,
                @NotBlank(message = "Label is required.") String label) {
    }

    record ItemsRequest(@NotEmpty List<@Valid Item> items) {
    }

    @RestController
    static class FixtureController {
        @PostMapping("/error-handler-fixture/items")
        public void items(@Valid @RequestBody ItemsRequest request) {
        }

        @PostMapping("/error-handler-fixture/format")
        public void format(@RequestBody Format format) {
        }
    }
}
