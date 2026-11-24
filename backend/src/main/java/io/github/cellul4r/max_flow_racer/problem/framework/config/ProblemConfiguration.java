package io.github.cellul4r.max_flow_racer.problem.framework.config;

import java.util.Random;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.problem.application.GenerateProblemPreviewUseCase;
import io.github.cellul4r.max_flow_racer.problem.application.ProblemSeedGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;

@Configuration
public class ProblemConfiguration {

    @Bean
    public GraphGenerator graphGenerator() {
        return new GraphGenerator();
    }

    @Bean
    public ProblemSeedGenerator problemSeedGenerator() {
        return new ProblemSeedGenerator(new Random());
    }

    @Bean
    public GenerateProblemPreviewUseCase generateProblemPreviewUseCase(
            GraphGenerator graphGenerator, ProblemSeedGenerator problemSeedGenerator) {
        return new GenerateProblemPreviewUseCase(graphGenerator, problemSeedGenerator);
    }
}
