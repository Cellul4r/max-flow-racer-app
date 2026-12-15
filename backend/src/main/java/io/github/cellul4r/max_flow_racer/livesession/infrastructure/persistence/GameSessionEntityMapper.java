package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.GameSessionEntity;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.SessionRoundEntity;

/**
 * Maps sessions between the domain and the entities. {@link #toDomain} must
 * run inside the transaction that loaded the entity, because it reads the
 * rounds.
 */
final class GameSessionEntityMapper {
    private GameSessionEntityMapper() {
    }

    /** A new session opens in the lobby, with its join code stored as text so a leading 0 is kept. */
    static GameSessionEntity toEntity(NewGameSession session) {
        GameSettings settings = session.settings();
        var entity = new GameSessionEntity(session.hostId(), session.sourceConfigurationId(),
                session.joinCode().value(), settings.title(), settings.description(), settings.difficulty(),
                settings.mode(), settings.penaltiesEnabled(), settings.spectatingEnabled(), SessionState.LOBBY,
                session.launchedAt());
        for (SessionRound round : session.schedule().rounds()) {
            entity.addRound(round.roundNumber(), round.problemId(), round.timeLimitMinutes(), round.state());
        }
        return entity;
    }

    static GameSession toDomain(GameSessionEntity entity) {
        List<SessionRound> rounds = entity.getRounds().stream()
                .sorted(Comparator.comparingInt(SessionRoundEntity::getRoundNumber))
                // Round times have no columns until Flyway V5; LS-4d maps them, so only PENDING rows load yet.
                .map(round -> new SessionRound(round.getRoundNumber(), round.getProblemId(),
                        round.getTimeLimitMinutes(), round.getState(), Optional.empty(), Optional.empty()))
                .toList();
        GameSettings settings = new GameSettings(entity.getTitle(), entity.getDescription(),
                entity.getDifficulty(), entity.getMode(), entity.isPenaltiesEnabled(), entity.isSpectatingEnabled());
        Long source = entity.getSourceConfigurationId();
        return new GameSession(entity.getId(), entity.getHostUserId(),
                source == null ? OptionalLong.empty() : OptionalLong.of(source),
                new JoinCode(entity.getJoinCode()), settings, entity.getState(), entity.getLaunchedAt(),
                new RoundSchedule<>(rounds));
    }
}
