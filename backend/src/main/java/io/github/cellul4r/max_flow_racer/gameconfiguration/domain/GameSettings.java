package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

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

    public static final int MAX_TITLE_LENGTH = 100;
    public static final int MAX_DESCRIPTION_LENGTH = 500;

    public GameSettings {
        if (title == null || title.isBlank()) {
            throw InvalidGameConfigurationException.inField("title", "Enter a title.");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            throw InvalidGameConfigurationException.inField("title",
                    "Keep the title to 100 characters or fewer.");
        }
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw InvalidGameConfigurationException.inField("description",
                    "Keep the description to 500 characters or fewer.");
        }
        if (difficulty == null || mode == null) {
            throw new InvalidGameConfigurationException("Difficulty and game mode must not be null");
        }
        if (mode == GameMode.GUIDED && penaltiesEnabled) {
            throw InvalidGameConfigurationException.inField("penaltiesEnabled",
                    "Penalties are only available in Challenge Mode.");
        }
    }
}
