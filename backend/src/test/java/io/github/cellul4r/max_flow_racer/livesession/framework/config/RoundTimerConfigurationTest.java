package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

import io.github.cellul4r.max_flow_racer.livesession.application.CloseDueRoundsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.framework.scheduling.RoundTimerJob;

/** Wiring only: the job runs unless switched off, and its interval can be set. The use case is a stand-in. */
class RoundTimerConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(RoundTimerConfiguration.class)
            .withBean(CloseDueRoundsUseCase.class, () -> mock(CloseDueRoundsUseCase.class));

    @Test
    void theJobTicksEverySecondByDefault() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(RoundTimerJob.class);
            assertThat(fixedDelays(context)).containsExactly(Duration.ofSeconds(1));
        });
    }

    @Test
    void theIntervalCanBeSetForADeployment() {
        runner.withPropertyValues("max-flow-racer.round-timer.interval=250ms")
                .run(context -> assertThat(fixedDelays(context)).containsExactly(Duration.ofMillis(250)));
    }

    @Test
    void theJobCanBeSwitchedOff() {
        runner.withPropertyValues("max-flow-racer.round-timer.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(RoundTimerJob.class);
                    assertThat(fixedDelays(context)).isEmpty();
                });
    }

    private static List<Duration> fixedDelays(ApplicationContext context) {
        return context.getBeansOfType(ScheduledTaskHolder.class).values().stream()
                .flatMap(holder -> holder.getScheduledTasks().stream())
                .map(ScheduledTask::getTask)
                .filter(FixedDelayTask.class::isInstance)
                .map(task -> ((FixedDelayTask) task).getIntervalDuration())
                .toList();
    }
}
