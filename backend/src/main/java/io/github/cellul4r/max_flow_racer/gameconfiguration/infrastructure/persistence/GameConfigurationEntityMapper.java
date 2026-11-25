package io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence;

import java.util.Comparator;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity.GameConfigurationEntity;
import io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity.RoundConfigurationEntity;

/**
 * Maps a loaded configuration entity to its domain snapshot. Must run inside
 * the transaction that loaded the entity, because it reads the rounds.
 */
final class GameConfigurationEntityMapper {
    private GameConfigurationEntityMapper() {
    }

    static GameConfiguration toDomain(GameConfigurationEntity entity) {
        List<RoundConfiguration> rounds = entity.getRounds().stream()
                .sorted(Comparator.comparingInt(RoundConfigurationEntity::getRoundNumber))
                .map(round -> new RoundConfiguration(entity.getId(), round.getRoundNumber(), round.getProblemId(),
                        round.getTimeLimitMinutes()))
                .toList();
        GameSettings settings = new GameSettings(entity.getTitle(), entity.getDescription(),
                entity.getDifficulty(), entity.getMode(), entity.isPenaltiesEnabled(), entity.isSpectatingEnabled());
        return new GameConfiguration(entity.getId(), entity.getOwnerUserId(), settings, entity.getRevision(),
                entity.getCreatedAt(), entity.getUpdatedAt(), new RoundSchedule<>(rounds));
    }
}
