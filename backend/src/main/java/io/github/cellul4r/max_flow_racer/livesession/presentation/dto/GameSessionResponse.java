package io.github.cellul4r.max_flow_racer.livesession.presentation.dto;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A launched session as its host sees it. The join code is a string, so a
 * leading 0 survives every client. The source configuration is {@code null}
 * once that configuration has been deleted. Problem IDs are shown because only
 * racers must not see future graphs (FR-027); the host ID is not exposed.
 * {@code serverTime} is when the server answered: a browser compares it with
 * its own clock, so every screen counts down to the same round times (FR-039).
 */
public record GameSessionResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "012345", pattern = "^[0-9]{6}$")
        String joinCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SessionState state,
        Long sourceConfigurationId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Difficulty difficulty,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) GameMode mode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean penaltiesEnabled,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean spectatingEnabled,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant launchedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<SessionRoundResponse> rounds,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant serverTime) {

    /** The session as it stands at the server time, which decides each round's real state. */
    public static GameSessionResponse from(GameSession session, Instant serverTime) {
        var settings = session.settings();
        var source = session.sourceConfigurationId();
        return new GameSessionResponse(
                session.id(),
                session.joinCode().value(),
                session.state(),
                source.isPresent() ? source.getAsLong() : null,
                settings.title(),
                settings.description(),
                settings.difficulty(),
                settings.mode(),
                settings.penaltiesEnabled(),
                settings.spectatingEnabled(),
                session.launchedAt(),
                session.rounds().stream().map(round -> SessionRoundResponse.from(round, serverTime)).toList(),
                serverTime);
    }
}
