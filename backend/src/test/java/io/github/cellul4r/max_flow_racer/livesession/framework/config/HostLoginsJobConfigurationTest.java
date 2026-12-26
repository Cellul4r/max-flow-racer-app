package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CheckHostLoginsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.framework.scheduling.HostLoginsJob;

/** HOST-AUTH HA-4: how often the logins of open host pages are checked. */
class HostLoginsJobConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(HostLoginsJobConfiguration.class)
            .withBean(CheckHostLoginsUseCase.class, () -> mock(CheckHostLoginsUseCase.class));

    @Test
    void theLoginsAreCheckedEveryTenSecondsByDefault() {
        runner.run(context -> {
            assertThat(fixedDelays(context)).containsExactly(Duration.ofSeconds(10));

            context.getBean(HostLoginsJob.class).tick();
            verify(context.getBean(CheckHostLoginsUseCase.class)).execute();
        });
    }

    @Test
    void theIntervalCanBeSet() {
        runner.withPropertyValues("max-flow-racer.host-logins.check-interval=2s")
                .run(context -> assertThat(fixedDelays(context)).containsExactly(Duration.ofSeconds(2)));
    }

    /** The full-context tests switch both jobs off, and call the use cases themselves. */
    @Test
    void theJobIsSwitchedOffTogetherWithTheRoundTimer() {
        runner.withPropertyValues("max-flow-racer.round-timer.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(HostLoginsJob.class));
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
