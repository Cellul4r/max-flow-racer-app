package io.github.cellul4r.max_flow_racer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class MaxFlowRacerApplicationTests extends PostgresContainerTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void contextLoads() {
	}

	/** API docs are opt-in per profile (dev, openapi), so a profile that forgets them exposes nothing. */
	@Test
	void apiDocsAndSwaggerUiAreOffByDefault() throws Exception {
		mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
		mvc.perform(get("/swagger-ui.html")).andExpect(status().isNotFound());
	}

}
