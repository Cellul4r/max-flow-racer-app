package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseAbandonedGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseIdleGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.framework.scheduling.RoundTimerJob;

/** Wiring only: the job runs unless switched off, and its interval can be set. The use case is a stand-in. */
class RoundTimerConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(RoundTimerConfiguration.class)
            .withBean(CloseDueRoundsUseCase.class, () -> mock(CloseDueRoundsUseCase.class))
            .withBean(CloseAbandonedGamesUseCase.class, () -> mock(CloseAbandonedGamesUseCase.class))
            .withBean(CloseIdleGamesUseCase.class, () -> mock(CloseIdleGamesUseCase.class));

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

    /** LS-7d, LS-8c: abandoned and forgotten games close by default, in dev too (owner, 2026-12-22). */
    @Test
    void theJobClosesAbandonedAndForgottenGamesByDefault() {
        runner.run(context -> {
            context.getBean(RoundTimerJob.class).tick();
            verify(context.getBean(CloseAbandonedGamesUseCase.class)).execute();
            verify(context.getBean(CloseIdleGamesUseCase.class)).execute();
        });
    }

    @Test
    void closingAbandonedGamesCanBeSwitchedOffWhileRoundsStillEndOnTime() {
        runner.withPropertyValues("max-flow-racer.close-abandoned-games.enabled=false")
                .run(context -> {
                    context.getBean(RoundTimerJob.class).tick();
                    verify(context.getBean(CloseDueRoundsUseCase.class)).execute();
                    verifyNoInteractions(context.getBean(CloseAbandonedGamesUseCase.class));
                });
    }

    /** The contract export runs on the dev database, so it must change no game there. */
    @Test
    void theContractExportRunsNoJob() {
        runner.withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=openapi")
                .run(context -> {
                    assertThat(context.getEnvironment().getProperty("server.port")).isEqualTo("18080");
                    assertThat(context).doesNotHaveBean(RoundTimerJob.class);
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
