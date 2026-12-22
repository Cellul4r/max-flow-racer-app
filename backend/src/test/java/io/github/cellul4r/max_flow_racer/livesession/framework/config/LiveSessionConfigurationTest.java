package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.cellul4r.max_flow_racer.config.ClockConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.GameConfigurationRepository;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerFinishedGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerRoundGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundDoorGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.AllowLiveSubscriptionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.ChangeAvatarUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.CheckJoinCodeUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.CloseAbandonedGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.CloseDueRoundsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.EndRoundByHostUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.EndRoundIfAllFinishedUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.GameClosedAnnouncer;
import io.github.cellul4r.max_flow_racer.livesession.application.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.GetGameSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.GetPlayerLobbyUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.GetRoundResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.GetScoreboardUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.HostPresenceLocks;
import io.github.cellul4r.max_flow_racer.livesession.application.IdentifyLiveViewerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.JoinSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.LaunchSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.ListLobbyPlayersUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.MarkHostsAwayAtStartupUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.PlayerFinishedUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.RemovePlayerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.RoundEndAnnouncer;
import io.github.cellul4r.max_flow_racer.livesession.application.ScoreboardAnnouncer;
import io.github.cellul4r.max_flow_racer.livesession.application.StartRoundUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.TrackHostPresenceUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.TrackPlayerConnectionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.AbandonedGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.CreateGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.EndRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.GameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.HostPresenceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.HostWatchersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.JoinLobbyGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadScoreboardGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.ParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.PlayerConnectionsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.RoundPlaceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.RoundTimerGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.StartRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCodeGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.RandomJoinCodeGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.AvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.RandomAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.RandomSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.framework.startup.HostsAwayAtStartup;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryHostWatchers;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryPlayerConnections;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaActiveRoundAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaGameResultsAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaGameSessionPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaParticipantPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaPlayerRoundAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaRoundDoorAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaRoundEndingAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaRoundProblemAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.ParticipantJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;
import io.github.cellul4r.max_flow_racer.problem.application.gateway.LoadProblemGraphGateway;

/**
 * Wiring only: the Spring Data repositories and the other modules' gateways are
 * stand-ins because no database runs here. Real persistence is covered by the
 * JPA adapter tests and the API integration tests.
 */
class LiveSessionConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ClockConfiguration.class, LiveSessionConfiguration.class)
            .withBean(GameSessionJpaRepository.class, () -> mock(GameSessionJpaRepository.class))
            .withBean(ParticipantJpaRepository.class, () -> mock(ParticipantJpaRepository.class))
            .withBean(SessionRoundJpaRepository.class, () -> mock(SessionRoundJpaRepository.class))
            .withBean(LoadProblemGraphGateway.class, () -> mock(LoadProblemGraphGateway.class))
            .withBean(GameConfigurationRepository.class, () -> mock(GameConfigurationRepository.class))
            .withBean(RoundAttemptsGateway.class, () -> mock(RoundAttemptsGateway.class))
            .withBean(LiveUpdatesGateway.class, () -> mock(LiveUpdatesGateway.class));

    @Test
    void wiresOneJpaAdapterForAllThreeSessionGateways() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            GameSessionRepository repository = context.getBean(GameSessionRepository.class);
            assertThat(repository).isInstanceOf(JpaGameSessionPersistenceAdapter.class);
            assertThat(context.getBean(CreateGameSessionGateway.class)).isSameAs(repository);
            assertThat(context.getBean(LoadGameSessionGateway.class)).isSameAs(repository);
            assertThat(context.getBean(StartRoundGateway.class)).isSameAs(repository);
            assertThat(context.getBean(HostPresenceGateway.class)).isSameAs(repository);
        });
    }

    @Test
    void drawsJoinCodesFromTheRandomGenerator() {
        runner.run(context -> assertThat(context.getBean(JoinCodeGenerator.class))
                .isInstanceOf(RandomJoinCodeGenerator.class));
    }

    @Test
    void registersTheLaunchGetAndStartRoundUseCases() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(LaunchSessionUseCase.class);
            assertThat(context).hasSingleBean(GetGameSessionUseCase.class);
            assertThat(context).hasSingleBean(StartRoundUseCase.class);
        });
    }

    @Test
    void wiresOneJpaAdapterForAllThreeSeatGateways() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            ParticipantRepository repository = context.getBean(ParticipantRepository.class);
            assertThat(repository).isInstanceOf(JpaParticipantPersistenceAdapter.class);
            assertThat(context.getBean(JoinLobbyGateway.class)).isSameAs(repository);
            assertThat(context.getBean(PlayerSeatGateway.class)).isSameAs(repository);
            assertThat(context.getBean(LobbyPlayersGateway.class)).isSameAs(repository);
        });
    }

    @Test
    void drawsSeatTokensAndAvatarsFromTheRandomGenerators() {
        runner.run(context -> {
            assertThat(context.getBean(SeatTokenGenerator.class)).isInstanceOf(RandomSeatTokenGenerator.class);
            assertThat(context.getBean(AvatarPicker.class)).isInstanceOf(RandomAvatarPicker.class);
        });
    }

    @Test
    void registersTheSixLobbyUseCases() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(CheckJoinCodeUseCase.class);
            assertThat(context).hasSingleBean(JoinSessionUseCase.class);
            assertThat(context).hasSingleBean(GetPlayerLobbyUseCase.class);
            assertThat(context).hasSingleBean(ChangeAvatarUseCase.class);
            assertThat(context).hasSingleBean(ListLobbyPlayersUseCase.class);
            assertThat(context).hasSingleBean(RemovePlayerUseCase.class);
        });
    }

    /** LS-6a: the live connection's guard asks these two. */
    @Test
    void registersTheLiveAccessUseCases() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(IdentifyLiveViewerUseCase.class);
            assertThat(context).hasSingleBean(AllowLiveSubscriptionUseCase.class);
        });
    }

    /** LS-6e: one in-memory record of who is connected, kept up to date and read by the host's player list. */
    @Test
    void registersTheConnectionTracking() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(PlayerConnectionsGateway.class);
            assertThat(context.getBean(PlayerConnectionsGateway.class)).isInstanceOf(InMemoryPlayerConnections.class);
            assertThat(context).hasSingleBean(TrackPlayerConnectionUseCase.class);
        });
    }

    /** LS-7c: who watches each game's host channel, kept in memory, and the hosts marked away at startup. */
    @Test
    void registersTheHostPresenceTracking() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(HostWatchersGateway.class);
            assertThat(context.getBean(HostWatchersGateway.class)).isInstanceOf(InMemoryHostWatchers.class);
            assertThat(context).hasSingleBean(TrackHostPresenceUseCase.class);
            assertThat(context).hasSingleBean(MarkHostsAwayAtStartupUseCase.class);
            assertThat(context).hasSingleBean(HostsAwayAtStartup.class);
        });
    }

    /** LS-7d: telling players their host is away and closing games, sharing the locks with the presence tracking. */
    @Test
    void registersTheClosingOfAbandonedGames() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(CloseAbandonedGamesUseCase.class);
            assertThat(context).hasSingleBean(GameClosedAnnouncer.class);
            assertThat(context).hasSingleBean(HostPresenceLocks.class);
            assertThat(context.getBean(AbandonedGamesGateway.class))
                    .isSameAs(context.getBean(HostPresenceGateway.class));
        });
    }

    /**
     * The contract export starts on the dev database, maybe beside a running
     * dev server: marking its hosts away would close games they are watching.
     */
    @Test
    void theContractExportMarksNoHostAway() {
        runner.withInitializer(context -> context.getEnvironment().addActiveProfile("openapi"))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(HostsAwayAtStartup.class);
                });
    }

    /** LS-6d: the live board, read on a page load and announced after each finish, from one results adapter. */
    @Test
    void registersTheLiveScoreboard() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(GetScoreboardUseCase.class);
            assertThat(context).hasSingleBean(ScoreboardAnnouncer.class);
            assertThat(context).hasSingleBean(PlayerFinishedUseCase.class);
            assertThat(context.getBean(LoadScoreboardGateway.class))
                    .isSameAs(context.getBean(LoadEndedRoundsGateway.class));
            assertThat(context.getBean(RoundPlaceGateway.class)).isInstanceOf(JpaRoundEndingAdapter.class);
        });
    }

    /** LS-6c: the three ways a round ends share one announcer. */
    @Test
    void registersOneRoundEndAnnouncer() {
        runner.run(context -> assertThat(context).hasSingleBean(RoundEndAnnouncer.class));
    }

    /** Gameplay's round lookup is answered from live-session's rounds. */
    @Test
    void wiresTheJpaRoundLookupForGameplay() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(RoundProblemGateway.class)).isInstanceOf(JpaRoundProblemAdapter.class);
        });
    }

    /**
     * Gameplay asks whether a round is open, saves through its door, and finds
     * a seat's player and rounds, from live-session's tables.
     */
    @Test
    void wiresTheJpaRoundClockAndDoorForGameplay() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ActiveRoundGateway.class)).isInstanceOf(JpaActiveRoundAdapter.class);
            assertThat(context.getBean(RoundDoorGateway.class)).isInstanceOf(JpaRoundDoorAdapter.class);
            assertThat(context.getBean(PlayerRoundGateway.class)).isInstanceOf(JpaPlayerRoundAdapter.class);
        });
    }

    /** Gameplay's "a player just finished" reaches the board and end-round path, which first finds the round's place. */
    @Test
    void givesGameplayWhatFollowsAFinish() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();

            context.getBean(PlayerFinishedGateway.class).playerFinished(5);

            verify(context.getBean(SessionRoundJpaRepository.class)).findPlaceById(5L);
        });
    }

    /** One adapter ends rounds for the host, the deadline job, and the last finish, and serves the job's reads. */
    @Test
    void wiresOneJpaAdapterForEndingRoundsAndTheDeadlineJob() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            EndRoundGateway ends = context.getBean(EndRoundGateway.class);
            assertThat(ends).isInstanceOf(JpaRoundEndingAdapter.class);
            assertThat(context.getBean(RoundTimerGateway.class)).isSameAs(ends);
        });
    }

    @Test
    void registersTheThreeWaysToEndARound() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(EndRoundByHostUseCase.class);
            assertThat(context).hasSingleBean(CloseDueRoundsUseCase.class);
            assertThat(context).hasSingleBean(EndRoundIfAllFinishedUseCase.class);
        });
    }

    @Test
    void wiresTheResultsReadsAndUseCases() {
        runner.run(context -> {
            assertThat(context.getBean(LoadEndedRoundsGateway.class)).isInstanceOf(JpaGameResultsAdapter.class);
            assertThat(context).hasSingleBean(GetRoundResultsUseCase.class);
            assertThat(context).hasSingleBean(GetGameResultsUseCase.class);
        });
    }

    /** A use case may be created before the adapter; it still finds the adapter by its role. */
    @Test
    void givesTheEndRoundRoleToABeanCreatedBeforeIt() {
        new ApplicationContextRunner()
                .withBean(EndsRounds.class)
                .withUserConfiguration(ClockConfiguration.class, LiveSessionConfiguration.class)
                .withBean(GameSessionJpaRepository.class, () -> mock(GameSessionJpaRepository.class))
                .withBean(ParticipantJpaRepository.class, () -> mock(ParticipantJpaRepository.class))
                .withBean(SessionRoundJpaRepository.class, () -> mock(SessionRoundJpaRepository.class))
                .withBean(LoadProblemGraphGateway.class, () -> mock(LoadProblemGraphGateway.class))
                .withBean(GameConfigurationRepository.class, () -> mock(GameConfigurationRepository.class))
                .withBean(RoundAttemptsGateway.class, () -> mock(RoundAttemptsGateway.class))
                .withBean(LiveUpdatesGateway.class, () -> mock(LiveUpdatesGateway.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(EndsRounds.class).rounds())
                            .isSameAs(context.getBean(JpaRoundEndingAdapter.class));
                });
    }

    record EndsRounds(EndRoundGateway rounds) {
    }
}
