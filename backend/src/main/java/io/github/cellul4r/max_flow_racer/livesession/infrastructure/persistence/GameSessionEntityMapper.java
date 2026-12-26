package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Function;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameClosing;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.SessionRoundEntity;

/**
 * Maps sessions between the domain and the entities. {@link #toDomain} and
 * {@link #writeProgress} must run inside the transaction that loaded the
 * entity, because they read the rounds.
 */
public final class GameSessionEntityMapper {
    private GameSessionEntityMapper() {
    }

    /**
     * A new session opens in the lobby, with its host away until they first
     * watch it, and its join code stored as text so a leading 0 is kept.
     */
    static GameSessionEntity toEntity(NewGameSession session) {
        GameSettings settings = session.settings();
        var entity = new GameSessionEntity(session.hostId(), session.sourceConfigurationId(),
                session.joinCode().value(), settings.title(), settings.description(), settings.difficulty(),
                settings.mode(), settings.penaltiesEnabled(), settings.spectatingEnabled(), SessionState.LOBBY,
                session.launchedAt());
        entity.recordProgress(SessionState.LOBBY, null, null, session.hostAbsence().since().orElse(null));
        for (SessionRound round : session.schedule().rounds()) {
            entity.addRound(round.roundNumber(), round.problemId(), round.timeLimitMinutes(), round.state());
        }
        return entity;
    }

    static GameSession toDomain(GameSessionEntity entity) {
        List<SessionRound> rounds = entity.getRounds().stream()
                .sorted(Comparator.comparingInt(SessionRoundEntity::getRoundNumber))
                .map(GameSessionEntityMapper::toDomain)
                .toList();
        GameSettings settings = new GameSettings(entity.getTitle(), entity.getDescription(),
                entity.getDifficulty(), entity.getMode(), entity.isPenaltiesEnabled(), entity.isSpectatingEnabled());
        Long source = entity.getSourceConfigurationId();
        return new GameSession(entity.getId(), entity.getHostUserId(),
                source == null ? OptionalLong.empty() : OptionalLong.of(source),
                new JoinCode(entity.getJoinCode()), settings, entity.getState(), entity.getLaunchedAt(),
                new RoundSchedule<>(rounds), hostAbsenceOf(entity), closingOf(entity));
    }

    static HostAbsence hostAbsenceOf(GameSessionEntity entity) {
        Instant left = entity.getHostDisconnectedAt();
        return left == null ? HostAbsence.none() : HostAbsence.since(left);
    }

    /**
     * A game that closed stores its closing as its end and reason. Whether
     * that fits the rounds spans rows, which no CHECK can see, so GameSession
     * refuses a stored reason that contradicts them.
     */
    private static Optional<GameClosing> closingOf(GameSessionEntity entity) {
        GameEndReason reason = entity.getEndReason();
        if (reason == null || reason == GameEndReason.COMPLETED) {
            return Optional.empty();
        }
        return Optional.of(new GameClosing(entity.getEndedAt(), reason));
    }

    /**
     * One round with its times. V5 stores a round's three start times
     * together and its end time with its reason, so each group is there or
     * not as a whole.
     */
    public static SessionRound toDomain(SessionRoundEntity round) {
        return new SessionRound(round.getRoundNumber(), round.getProblemId(), round.getTimeLimitMinutes(),
                round.getState(), timingOf(round), endingOf(round));
    }

    /**
     * Copies a changed game back into the entity it was loaded from: the
     * game's state, end, end reason, and host absence, and each round's
     * state and times. Frozen values
     * never change, so a game with another ID or other rounds is refused.
     */
    static void writeProgress(GameSession game, GameSessionEntity entity) {
        requireSameGame(game, entity);
        entity.recordProgress(game.state(), game.endedAt().orElse(null), game.endReason().orElse(null),
                game.hostAbsence().since().orElse(null));
        for (SessionRoundEntity row : entity.getRounds()) {
            recordRound(game.rounds().get(row.getRoundNumber() - 1), row);
        }
    }

    private static Optional<RoundTiming> timingOf(SessionRoundEntity round) {
        if (round.getCountdownStartedAt() == null) {
            return Optional.empty();
        }
        return Optional.of(new RoundTiming(round.getCountdownStartedAt(), round.getStartedAt(),
                round.getDeadlineAt()));
    }

    private static Optional<RoundEnding> endingOf(SessionRoundEntity round) {
        if (round.getEndedAt() == null) {
            return Optional.empty();
        }
        return Optional.of(new RoundEnding(round.getEndedAt(), round.getEndReason()));
    }

    private static void recordRound(SessionRound round, SessionRoundEntity row) {
        row.recordProgress(round.state(),
                timeOf(round.timing(), RoundTiming::countdownStartedAt),
                timeOf(round.timing(), RoundTiming::startedAt),
                timeOf(round.timing(), RoundTiming::deadlineAt),
                timeOf(round.ending(), RoundEnding::endedAt),
                round.ending().map(RoundEnding::reason).orElse(null));
    }

    /** The time, or NULL until the round has it. */
    private static <T> Instant timeOf(Optional<T> times, Function<T, Instant> time) {
        return times.map(time).orElse(null);
    }

    private static void requireSameGame(GameSession game, GameSessionEntity entity) {
        if (game == null || entity == null) {
            throw new IllegalArgumentException("Game and entity must not be null");
        }
        if (game.id() != entity.getId()) {
            throw new IllegalArgumentException("Game " + game.id() + " cannot be written to session row "
                    + entity.getId());
        }
        List<Integer> storedNumbers = entity.getRounds().stream()
                .map(SessionRoundEntity::getRoundNumber)
                .sorted()
                .toList();
        List<Integer> gameNumbers = game.rounds().stream().map(SessionRound::roundNumber).toList();
        if (!storedNumbers.equals(gameNumbers)) {
            throw new IllegalArgumentException("Game " + game.id() + " has rounds " + gameNumbers
                    + " but its row has " + storedNumbers);
        }
    }
}
