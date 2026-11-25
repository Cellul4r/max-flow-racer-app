package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;

/**
 * The host-editable settings of a game configuration, valid by construction.
 * The title is kept exactly as entered (no trimming); the description is
 * optional (FR-008). Difficulty and mode are required (FR-011, FR-012), and
 * score penalties exist only in Challenge Mode (FR-013).
 */
public record GameSettings(
        String title,
        String description,
        Difficulty difficulty,
        GameMode mode,
        boolean penaltiesEnabled,
        boolean spectatingEnabled) {

    public GameSettings {
        if (title == null || title.isBlank()) {
            throw new InvalidGameConfigurationException("Configuration title must not be null or blank");
        }
        if (difficulty == null || mode == null) {
            throw new InvalidGameConfigurationException("Difficulty and game mode must not be null");
        }
        if (mode == GameMode.GUIDED && penaltiesEnabled) {
            throw new InvalidGameConfigurationException("Penalties can only be enabled in Challenge Mode");
        }
    }
}
