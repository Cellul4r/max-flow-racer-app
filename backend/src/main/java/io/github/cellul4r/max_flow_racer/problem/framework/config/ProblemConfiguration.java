package io.github.cellul4r.max_flow_racer.problem.framework.config;

import java.util.Random;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.cellul4r.max_flow_racer.problem.application.GenerateProblemPreviewUseCase;
import io.github.cellul4r.max_flow_racer.problem.application.GetProblemUseCase;
import io.github.cellul4r.max_flow_racer.problem.application.ProblemSeedGenerator;
import io.github.cellul4r.max_flow_racer.problem.application.gateway.LoadProblemGateway;
import io.github.cellul4r.max_flow_racer.problem.application.gateway.ProblemRepository;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.JpaProblemPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;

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

    /**
     * One adapter serves both problem reads. Declared as the combined type, so
     * a bean in another module that needs only the graph read finds it even
     * when Spring creates that bean first.
     */
    @Bean
    public ProblemRepository problemRepository(GraphProblemJpaRepository problems) {
        return new JpaProblemPersistenceAdapter(problems);
    }

    @Bean
    public GetProblemUseCase getProblemUseCase(LoadProblemGateway gateway) {
        return new GetProblemUseCase(gateway);
    }
}
