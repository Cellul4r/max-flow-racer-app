package io.github.cellul4r.max_flow_racer.problem.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.cellul4r.max_flow_racer.problem.application.GetProblemUseCase;
import io.github.cellul4r.max_flow_racer.problem.application.gateway.LoadProblemGateway;
import io.github.cellul4r.max_flow_racer.problem.application.gateway.LoadProblemGraphGateway;
import io.github.cellul4r.max_flow_racer.problem.application.gateway.ProblemRepository;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.JpaProblemPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.repository.GraphProblemJpaRepository;

/**
 * Wiring only: the Spring Data repository is a stand-in because no database
 * runs here. Real persistence is covered by {@code JpaProblemPersistenceAdapterTest}.
 */
class ProblemConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ProblemConfiguration.class)
            .withBean(GraphProblemJpaRepository.class, () -> mock(GraphProblemJpaRepository.class));

    @Test
    void wiresOneJpaAdapterForTheHostAndPlayerReads() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            ProblemRepository repository = context.getBean(ProblemRepository.class);
            assertThat(repository).isInstanceOf(JpaProblemPersistenceAdapter.class);
            assertThat(context.getBean(LoadProblemGateway.class)).isSameAs(repository);
            assertThat(context.getBean(LoadProblemGraphGateway.class)).isSameAs(repository);
        });
    }

    /**
     * Another module's bean that needs the graph read and is created first:
     * Spring then matches by the bean method's declared type, so the bean must
     * be declared as the combined repository, not as one of its roles.
     */
    @Test
    void givesTheGraphReadToABeanCreatedBeforeIt() {
        new ApplicationContextRunner()
                .withBean(GraphReader.class)
                .withUserConfiguration(ProblemConfiguration.class)
                .withBean(GraphProblemJpaRepository.class, () -> mock(GraphProblemJpaRepository.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(GraphReader.class).graphs())
                            .isSameAs(context.getBean(ProblemRepository.class));
                });
    }

    record GraphReader(LoadProblemGraphGateway graphs) {
    }

    @Test
    void registersTheGetProblemUseCase() {
        runner.run(context -> assertThat(context).hasSingleBean(GetProblemUseCase.class));
    }
}
