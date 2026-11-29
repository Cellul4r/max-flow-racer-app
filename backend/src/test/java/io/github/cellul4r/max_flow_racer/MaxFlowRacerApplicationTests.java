package io.github.cellul4r.max_flow_racer;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

@SpringBootTest
@ActiveProfiles("test")
class MaxFlowRacerApplicationTests extends PostgresContainerTest {

	@Test
	void contextLoads() {
	}

}
