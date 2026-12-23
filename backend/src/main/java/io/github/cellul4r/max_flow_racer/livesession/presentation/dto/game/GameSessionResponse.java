package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.game;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A launched session as its host sees it. The join code is a string, so a
 * leading 0 survives every client. The source configuration is {@code null}
 * once that configuration has been deleted. Problem IDs are shown because only
 * racers must not see future graphs (FR-027); the host ID is not exposed.
 * {@code serverTime} is when the server answered: a browser compares it with
 * its own clock, so every screen counts down to the same round times (FR-039).
 * The host sees their own absence from its start; players only after the
 * grace ({@code PlayerLobbyResponse}).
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
        @Schema(description = "Since when the host is away: no live page of theirs watches this game. "
                + "Null while one does, and once the game is FINISHED.")
        Instant hostAwaySince,
        @Schema(description = "When the game closes at the earliest if the host stays away; a running round ends on "
                + "its own first. Null when hostAwaySince is.")
        Instant closesAt,
        @Schema(description = "When the game closes if no round starts: 8 hours after its launch, or after its last "
                + "round ended. Null while a round is running, which is never cut short, and once the game is FINISHED.")
        Instant openUntil,
        @Schema(description = "Why the game is FINISHED; null until then.") GameEndReason endReason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant serverTime) {

    /** The session as it stands at the server time, which decides each round's real state. */
    public static GameSessionResponse from(GameSession session, Instant serverTime) {
        var settings = session.settings();
        var source = session.sourceConfigurationId();
        var absence = session.hostAbsence().whileOpen(session.state());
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
                absence.since().orElse(null),
                absence.closesAt().orElse(null),
                session.openUntil().orElse(null),
                session.endReason().orElse(null),
                serverTime);
    }
}
