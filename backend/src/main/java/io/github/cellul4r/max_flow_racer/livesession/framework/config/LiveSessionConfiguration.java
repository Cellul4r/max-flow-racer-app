package io.github.cellul4r.max_flow_racer.livesession.framework.config;

import java.security.SecureRandom;
import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.ActiveRoundGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerFinishedGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.PlayerRoundGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundAttemptsGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundDoorGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundPenaltiesGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.RoundProblemGateway;
import io.github.cellul4r.max_flow_racer.gameplay.application.gateway.WrongFinalAnswerGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.game.GetGameSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.game.LaunchSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.game.CreateGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.game.GameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.game.LoadGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AbandonedGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.EndGameGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.CloseHostConnectionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnectionsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostLoginsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostPresenceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostWatchersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.IdleGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.UnfinishedGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.PlayerConnectionsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinLobbyGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.ParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadScoreboardGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.EndRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlaceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundTimerGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.SkipCountdownGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.StartRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseAbandonedGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.CheckHostLoginsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseIdleGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.EndGameByHostUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.GameClosedAnnouncer;
import io.github.cellul4r.max_flow_racer.livesession.application.host.HostPresenceLocks;
import io.github.cellul4r.max_flow_racer.livesession.application.host.MarkHostsAwayAtStartupUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.host.TrackHostPresenceUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.AllowLiveSubscriptionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.IdentifyLivePlayerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.live.TrackPlayerConnectionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.ChangeAvatarUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.CheckJoinCodeUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.GetPlayerLobbyUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.LeaveLobbyUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.ListLobbyPlayersUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.player.RemovePlayerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetRoundResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetScoreboardUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.ScoreboardAnnouncer;
import io.github.cellul4r.max_flow_racer.livesession.application.round.AnnounceWrongAnswerUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.EndRoundByHostUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.EndRoundIfAllFinishedUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.PlayerFinishedUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.RoundEndAnnouncer;
import io.github.cellul4r.max_flow_racer.livesession.application.round.SkipCountdownUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.StartRoundUseCase;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCodeGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.RandomJoinCodeGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.AvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.RandomAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.RandomSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.framework.startup.HostsAwayAtStartup;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryHostConnections;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryHostWatchers;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryPlayerConnections;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaGameResultsAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaGameSessionPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaParticipantPersistenceAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.JpaRoundEndingAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay.JpaActiveRoundAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay.JpaPlayerRoundAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay.JpaRoundDoorAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay.JpaRoundPenaltiesAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.gameplay.JpaRoundProblemAdapter;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.GameSessionJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.ParticipantJpaRepository;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.repository.SessionRoundJpaRepository;
import io.github.cellul4r.max_flow_racer.problem.application.gateway.LoadProblemGraphGateway;

/**
 * Picks the real class behind each live-session port. This is the only place
 * that knows the JPA adapters exist; the use cases see only their gateways.
 */
@Configuration
public class LiveSessionConfiguration {

    /** One adapter serves both session gateways. */
    @Bean
    GameSessionRepository gameSessionRepository(GameSessionJpaRepository sessions,
            ParticipantJpaRepository participants) {
        return new JpaGameSessionPersistenceAdapter(sessions, participants);
    }

    /** SecureRandom, so the next join code can't be predicted from earlier ones. */
    @Bean
    JoinCodeGenerator joinCodeGenerator() {
        return new RandomJoinCodeGenerator(new SecureRandom());
    }

    @Bean
    LaunchSessionUseCase launchSessionUseCase(LoadGameConfigurationGateway configurations,
            CreateGameSessionGateway sessions, JoinCodeGenerator codes, Clock clock) {
        return new LaunchSessionUseCase(configurations, sessions, codes, clock);
    }

    @Bean
    GetGameSessionUseCase getGameSessionUseCase(LoadGameSessionGateway sessions) {
        return new GetGameSessionUseCase(sessions);
    }

    @Bean
    IdentifyLivePlayerUseCase identifyLivePlayerUseCase(PlayerSeatGateway seats) {
        return new IdentifyLivePlayerUseCase(seats);
    }

    @Bean
    AllowLiveSubscriptionUseCase allowLiveSubscriptionUseCase(LoadGameSessionGateway sessions) {
        return new AllowLiveSubscriptionUseCase(sessions);
    }

    /**
     * Who is connected now (LS-6e), kept in memory for the one backend
     * instance; the STOMP publisher reads it to close a removed player's
     * connections, and the host's player list to say who is connected.
     */
    @Bean
    PlayerConnectionsGateway playerConnectionsGateway() {
        return new InMemoryPlayerConnections();
    }

    @Bean
    TrackPlayerConnectionUseCase trackPlayerConnectionUseCase(PlayerConnectionsGateway connections,
            LiveUpdatesGateway live) {
        return new TrackPlayerConnectionUseCase(connections, live);
    }

    /** Who watches each game's host channel now (LS-7c), kept in memory for the one backend instance. */
    @Bean
    HostWatchersGateway hostWatchersGateway() {
        return new InMemoryHostWatchers();
    }

    @Bean
    HostConnectionsGateway hostConnectionsGateway() {
        return new InMemoryHostConnections();
    }

    @Bean
    CheckHostLoginsUseCase checkHostLoginsUseCase(HostConnectionsGateway connections, HostWatchersGateway watchers,
            UnfinishedGamesGateway games, HostLoginsGateway logins, CloseHostConnectionGateway close) {
        return new CheckHostLoginsUseCase(connections, watchers, games, logins, close);
    }

    @Bean
    TrackHostPresenceUseCase trackHostPresenceUseCase(HostWatchersGateway watchers, HostPresenceGateway presence,
            HostPresenceLocks locks, LiveUpdatesGateway live, Clock clock) {
        return new TrackHostPresenceUseCase(watchers, presence, locks, live, clock);
    }

    /** Shared by the presence tracking and the closing job, so players hear "away" and "back" in order. */
    @Bean
    HostPresenceLocks hostPresenceLocks() {
        return new HostPresenceLocks();
    }

    @Bean
    GameClosedAnnouncer gameClosedAnnouncer(LoadEndedRoundsGateway endedRounds, LobbyPlayersGateway players,
            LiveUpdatesGateway live) {
        return new GameClosedAnnouncer(endedRounds, players, live);
    }

    /** LS-7d: called by the deadline job on every tick, after the rounds. */
    @Bean
    CloseAbandonedGamesUseCase closeAbandonedGamesUseCase(AbandonedGamesGateway games, HostPresenceLocks locks,
            LiveUpdatesGateway live, GameClosedAnnouncer closedAnnouncer, Clock clock) {
        return new CloseAbandonedGamesUseCase(games, locks, live, closedAnnouncer, clock);
    }

    /** LS-8c: called by the deadline job last on every tick. */
    @Bean
    CloseIdleGamesUseCase closeIdleGamesUseCase(IdleGamesGateway games, GameClosedAnnouncer closedAnnouncer,
            Clock clock) {
        return new CloseIdleGamesUseCase(games, closedAnnouncer, clock);
    }

    @Bean
    MarkHostsAwayAtStartupUseCase markHostsAwayAtStartupUseCase(HostPresenceGateway presence, Clock clock) {
        return new MarkHostsAwayAtStartupUseCase(presence, clock);
    }

    /**
     * Counts every unfinished game's host as away once the beans exist, before
     * the server starts (LS-7c). Not for the contract export: it starts on the
     * dev database, maybe beside a dev server whose hosts are watching.
     */
    @Bean
    @Profile("!openapi")
    HostsAwayAtStartup hostsAwayAtStartup(MarkHostsAwayAtStartupUseCase markHostsAway) {
        return new HostsAwayAtStartup(markHostsAway);
    }

    /** One adapter serves all three seat gateways. */
    @Bean
    ParticipantRepository participantRepository(ParticipantJpaRepository participants,
            GameSessionJpaRepository sessions, Clock clock) {
        return new JpaParticipantPersistenceAdapter(participants, sessions, clock);
    }

    /** SecureRandom, so a seat token can't be guessed from others. */
    @Bean
    SeatTokenGenerator seatTokenGenerator() {
        return new RandomSeatTokenGenerator(new SecureRandom());
    }

    @Bean
    AvatarPicker avatarPicker() {
        return new RandomAvatarPicker(new SecureRandom());
    }

    @Bean
    CheckJoinCodeUseCase checkJoinCodeUseCase(JoinLobbyGateway lobbies) {
        return new CheckJoinCodeUseCase(lobbies);
    }

    @Bean
    JoinSessionUseCase joinSessionUseCase(JoinLobbyGateway lobbies, PlayerSeatGateway seats,
            SeatTokenGenerator tokens, AvatarPicker avatars, Clock clock, LiveUpdatesGateway live) {
        return new JoinSessionUseCase(lobbies, seats, tokens, avatars, clock, live);
    }

    @Bean
    GetPlayerLobbyUseCase getPlayerLobbyUseCase(PlayerSeatGateway seats, LobbyPlayersGateway players) {
        return new GetPlayerLobbyUseCase(seats, players);
    }

    @Bean
    ChangeAvatarUseCase changeAvatarUseCase(PlayerSeatGateway seats, LiveUpdatesGateway live) {
        return new ChangeAvatarUseCase(seats, live);
    }

    @Bean
    ListLobbyPlayersUseCase listLobbyPlayersUseCase(LoadGameSessionGateway sessions, LobbyPlayersGateway players,
            PlayerConnectionsGateway connections) {
        return new ListLobbyPlayersUseCase(sessions, players, connections);
    }

    @Bean
    LeaveLobbyUseCase leaveLobbyUseCase(JoinLobbyGateway lobbies, PlayerSeatGateway seats, Clock clock,
            LiveUpdatesGateway live) {
        return new LeaveLobbyUseCase(lobbies, seats, clock, live);
    }

    @Bean
    RemovePlayerUseCase removePlayerUseCase(LobbyPlayersGateway players, Clock clock, LiveUpdatesGateway live) {
        return new RemovePlayerUseCase(players, clock, live);
    }

    @Bean
    StartRoundUseCase startRoundUseCase(StartRoundGateway rounds, Clock clock, LiveUpdatesGateway live) {
        return new StartRoundUseCase(rounds, clock, live);
    }

    @Bean
    SkipCountdownUseCase skipCountdownUseCase(SkipCountdownGateway rounds, Clock clock, LiveUpdatesGateway live) {
        return new SkipCountdownUseCase(rounds, clock, live);
    }

    /**
     * One adapter serves the three ways a round ends, the host's end of a
     * game, and the deadline job's reads. Declared as the class, so a bean that needs only one role finds
     * it even when Spring creates that bean first.
     */
    @Bean
    JpaRoundEndingAdapter roundEndingAdapter(GameSessionJpaRepository sessions, SessionRoundJpaRepository rounds,
            ParticipantJpaRepository participants, RoundAttemptsGateway attempts) {
        return new JpaRoundEndingAdapter(sessions, rounds, participants, attempts);
    }

    /** LS-6c: the one way all three round ends are announced. */
    @Bean
    RoundEndAnnouncer roundEndAnnouncer(LoadEndedRoundsGateway endedRounds, LobbyPlayersGateway players,
            LiveUpdatesGateway live) {
        return new RoundEndAnnouncer(endedRounds, players, live);
    }

    @Bean
    EndRoundByHostUseCase endRoundByHostUseCase(EndRoundGateway rounds, Clock clock,
            RoundEndAnnouncer announcer) {
        return new EndRoundByHostUseCase(rounds, clock, announcer);
    }

    /** LS-8d: the host's "End game", with the running round if there is one. */
    @Bean
    EndGameByHostUseCase endGameByHostUseCase(EndGameGateway games, Clock clock, RoundEndAnnouncer roundAnnouncer,
            GameClosedAnnouncer closedAnnouncer) {
        return new EndGameByHostUseCase(games, clock, roundAnnouncer, closedAnnouncer);
    }

    @Bean
    EndRoundIfAllFinishedUseCase endRoundIfAllFinishedUseCase(EndRoundGateway rounds, Clock clock,
            RoundEndAnnouncer announcer) {
        return new EndRoundIfAllFinishedUseCase(rounds, clock, announcer);
    }

    @Bean
    CloseDueRoundsUseCase closeDueRoundsUseCase(RoundTimerGateway timer, EndRoundGateway rounds, Clock clock,
            RoundEndAnnouncer announcer) {
        return new CloseDueRoundsUseCase(timer, rounds, clock, announcer);
    }

    /**
     * Reads a game's ended rounds and their attempts, through gameplay's port,
     * for the results pages, and a round's live board (LS-6d). Declared as the
     * class, so both roles find the one adapter.
     */
    @Bean
    JpaGameResultsAdapter gameResultsAdapter(GameSessionJpaRepository sessions, RoundAttemptsGateway attempts) {
        return new JpaGameResultsAdapter(sessions, attempts);
    }

    /** LS-6d: the host's live board, read on a page load. */
    @Bean
    GetScoreboardUseCase getScoreboardUseCase(LoadScoreboardGateway scoreboards, LobbyPlayersGateway players) {
        return new GetScoreboardUseCase(scoreboards, players);
    }

    /** LS-6d: the host's live board, announced after each finish. */
    @Bean
    ScoreboardAnnouncer scoreboardAnnouncer(LoadScoreboardGateway scoreboards, LobbyPlayersGateway players,
            LiveUpdatesGateway live) {
        return new ScoreboardAnnouncer(scoreboards, players, live);
    }

    /** LS-6d: the board first, then the end of the round if everyone has finished. */
    @Bean
    PlayerFinishedUseCase playerFinishedUseCase(RoundPlaceGateway places, ScoreboardAnnouncer scoreboard,
            EndRoundIfAllFinishedUseCase endRound) {
        return new PlayerFinishedUseCase(places, scoreboard, endRound);
    }

    /** WEB-11a: the board again after a wrong final answer, which its line counts. */
    @Bean
    AnnounceWrongAnswerUseCase announceWrongAnswerUseCase(RoundPlaceGateway places, ScoreboardAnnouncer scoreboard) {
        return new AnnounceWrongAnswerUseCase(places, scoreboard);
    }

    @Bean
    GetRoundResultsUseCase getRoundResultsUseCase(LoadEndedRoundsGateway endedRounds, LobbyPlayersGateway players,
            PlayerSeatGateway seats) {
        return new GetRoundResultsUseCase(endedRounds, players, seats);
    }

    @Bean
    GetGameResultsUseCase getGameResultsUseCase(LoadEndedRoundsGateway endedRounds, LobbyPlayersGateway players,
            PlayerSeatGateway seats) {
        return new GetGameResultsUseCase(endedRounds, players, seats);
    }

    /** Gameplay's round lookup: a round's graph and its game's mode, from live-session's rounds. */
    @Bean
    RoundProblemGateway roundProblemGateway(SessionRoundJpaRepository rounds, LoadProblemGraphGateway graphs) {
        return new JpaRoundProblemAdapter(rounds, graphs);
    }

    /** Gameplay's "is the round open?", answered from the round's saved times. */
    @Bean
    ActiveRoundGateway activeRoundGateway(SessionRoundJpaRepository rounds) {
        return new JpaActiveRoundAdapter(rounds);
    }

    /** Gameplay's "do wrong final answers cost points?", answered from the round's game. */
    @Bean
    RoundPenaltiesGateway roundPenaltiesGateway(SessionRoundJpaRepository rounds) {
        return new JpaRoundPenaltiesAdapter(rounds);
    }

    /** Gameplay's round door: attempt saves hold it open, and ending the round shuts it. */
    @Bean
    RoundDoorGateway roundDoorGateway(SessionRoundJpaRepository rounds) {
        return new JpaRoundDoorAdapter(rounds);
    }

    /**
     * Gameplay's "a player just finished": the host's live board (LS-6d),
     * then the end of the round as ALL_FINISHED once everyone has (FR-044).
     */
    @Bean
    PlayerFinishedGateway playerFinishedGateway(PlayerFinishedUseCase finished) {
        return finished::execute;
    }

    /** Gameplay's "a final answer was wrong": the host's live board counts it (WEB-11a). */
    @Bean
    WrongFinalAnswerGateway wrongFinalAnswerGateway(AnnounceWrongAnswerUseCase wrongAnswer) {
        return wrongAnswer::execute;
    }

    /** Gameplay's seat and round lookup: the player behind a seat cookie, and a round of their own game. */
    @Bean
    PlayerRoundGateway playerRoundGateway(ParticipantJpaRepository participants, SessionRoundJpaRepository rounds,
            Clock clock) {
        return new JpaPlayerRoundAdapter(participants, rounds, clock);
    }
}
