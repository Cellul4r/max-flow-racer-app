package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.params.provider.Arguments;
import org.mockito.ArgumentCaptor;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ExistingProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.RoundInput;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.NewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RetainedProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.CreateGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.LoadGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.UpdateGameConfigurationGateway;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameSettings;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.InvalidGameConfigurationException;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundConfiguration;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

/**
 * Shared inputs, saved snapshots, and gateway stubs for the game configuration
 * use-case tests. Gateways are mocks: unstubbed reads return empty results, so
 * unowned and missing configurations need no setup. Database transaction
 * guarantees are covered by the JPA adapter tests.
 */
final class GameConfigurationFixtures {
    static final long OWNER = 12;
    static final Instant NOW = Instant.parse("2026-11-08T12:00:00Z");
    static final String INVALID_COMMANDS =
            "io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationFixtures#invalidCommands";

    private GameConfigurationFixtures() {
    }

    static Clock fixedClock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    /** Makes the gateway return this configuration for its own ID and owner only. */
    static GameConfiguration stubOwned(LoadGameConfigurationGateway gateway, GameConfiguration configuration) {
        when(gateway.findByIdAndOwnerId(configuration.id(), configuration.ownerId()))
                .thenReturn(Optional.of(configuration));
        return configuration;
    }

    /** Makes create return the saved snapshot with the given adapter-assigned IDs. */
    static void stubCreate(CreateGameConfigurationGateway gateway, long configurationId, long firstNewProblemId) {
        when(gateway.create(any())).thenAnswer(invocation ->
                saved(configurationId, invocation.<ConfigurationToSave>getArgument(0), firstNewProblemId));
    }

    /** Makes every update succeed, assigning sequential IDs to new problems. */
    static void stubUpdate(UpdateGameConfigurationGateway gateway, long firstNewProblemId) {
        when(gateway.updateIfRevisionMatches(anyLong(), anyLong(), any())).thenAnswer(invocation ->
                Optional.of(saved(invocation.<Long>getArgument(0), invocation.<ConfigurationToSave>getArgument(2),
                        firstNewProblemId)));
    }

    static ConfigurationToSave capturedCreate(CreateGameConfigurationGateway gateway) {
        var captor = ArgumentCaptor.forClass(ConfigurationToSave.class);
        verify(gateway).create(captor.capture());
        return captor.getValue();
    }

    static ConfigurationToSave capturedUpdate(UpdateGameConfigurationGateway gateway, long id,
            long expectedRevision) {
        var captor = ArgumentCaptor.forClass(ConfigurationToSave.class);
        verify(gateway).updateIfRevisionMatches(eq(id), eq(expectedRevision), captor.capture());
        return captor.getValue();
    }

    static List<NewProblem> newProblems(ConfigurationToSave configuration) {
        return configuration.rounds().stream()
                .map(RoundToSave::problem)
                .filter(NewProblem.class::isInstance)
                .map(NewProblem.class::cast)
                .toList();
    }

    /** What an adapter returns after saving: retained problems keep IDs, new ones get sequential IDs. */
    static GameConfiguration saved(long id, ConfigurationToSave configuration, long firstNewProblemId) {
        long nextProblemId = firstNewProblemId;
        var rounds = new ArrayList<RoundConfiguration>();
        for (var round : configuration.rounds()) {
            long problemId = switch (round.problem()) {
                case RetainedProblem retained -> retained.problemId();
                case NewProblem ignored -> nextProblemId++;
            };
            rounds.add(new RoundConfiguration(id, round.roundNumber(), problemId, round.timeLimitMinutes()));
        }
        return new GameConfiguration(id, configuration.ownerId(), configuration.settings(),
                configuration.revision(), configuration.createdAt(), configuration.updatedAt(),
                new RoundSchedule<>(rounds));
    }

    static GameConfiguration configuration(long id, long ownerId, long revision) {
        var settings = new GameSettings("Game", null, Difficulty.EASY, GameMode.GUIDED, false, false);
        return new GameConfiguration(id, ownerId, settings, revision, NOW.minusSeconds(3600), NOW.minusSeconds(60),
                new RoundSchedule<>(List.of(new RoundConfiguration(id, 1, 10, 7),
                        new RoundConfiguration(id, 2, 11, 7), new RoundConfiguration(id, 3, 12, 7))));
    }

    static Input retainedInput(GameConfiguration configuration) {
        var input = new Input();
        GameSettings settings = configuration.settings();
        input.title = settings.title();
        input.description = settings.description();
        input.difficulty = settings.difficulty();
        input.mode = settings.mode();
        input.penalties = settings.penaltiesEnabled();
        input.spectating = settings.spectatingEnabled();
        input.rounds = configuration.rounds().stream().map(round -> new RoundInput(round.roundNumber(),
                round.timeLimitMinutes(), new ExistingProblem(round.problemId()))).toList();
        return input;
    }

    static Stream<Arguments> invalidCommands() {
        return Stream.of(
                invalid("null title", input -> input.title = null),
                invalid("empty title", input -> input.title = ""),
                invalid("blank title", input -> input.title = " \t\n "),
                invalid("null difficulty", input -> input.difficulty = null),
                invalid("null mode", input -> input.mode = null),
                invalid("Guided penalties", input -> input.penalties = true),
                invalid("no rounds", input -> input.rounds = List.of()),
                invalid("four rounds", input -> input.rounds = List.of(
                        previewRound(1), previewRound(2), previewRound(3), previewRound(4))),
                invalid("duplicate round", input -> input.rounds = List.of(previewRound(1), previewRound(1))),
                invalid("unordered rounds", input -> input.rounds = List.of(previewRound(2), previewRound(1))),
                invalid("missing first", input -> input.rounds = List.of(previewRound(2))),
                invalid("numbering gap", input -> input.rounds = List.of(previewRound(1), previewRound(3))),
                invalid("zero round number", input -> input.rounds = List.of(previewRound(0))),
                invalid("negative round number", input -> input.rounds = List.of(previewRound(-1))),
                invalid("zero minutes", input -> input.rounds = List.of(previewRound(1, 0, 42))),
                invalid("negative minutes", input -> input.rounds = List.of(previewRound(1, -1, 42))),
                invalid("missing selection", input -> input.rounds = List.of(new RoundInput(1, 7, null))),
                invalid("old generator version", input -> input.rounds = List.of(
                        new RoundInput(1, 7, new PreviewProblem(42, "dag-v0")))),
                invalid("nonexact version", input -> input.rounds = List.of(
                        new RoundInput(1, 7, new PreviewProblem(42, "DAG-V1")))),
                invalid("missing version", input -> input.rounds = List.of(
                        new RoundInput(1, 7, new PreviewProblem(42, null)))),
                invalid("invalid last round", input -> input.rounds = List.of(previewRound(1),
                        new RoundInput(2, 7, new PreviewProblem(42, "unsupported")))));
    }

    private static Arguments invalid(String name, Consumer<Input> change) {
        return Arguments.of(name, change);
    }

    /** A round whose problem can't be used: the host is asked to regenerate that round's problem. */
    static void assertNeedsNewProblem(InvalidGameConfigurationException thrown, int roundIndex) {
        assertEquals("This round needs a new problem. Regenerate it.", thrown.getMessage());
        assertEquals(Optional.of("rounds[" + roundIndex + "].problem"), thrown.field());
    }

    static RoundInput previewRound(int number) {
        return previewRound(number, 7, 42);
    }

    static RoundInput previewRound(int number, int minutes, long seed) {
        return new RoundInput(number, minutes, new PreviewProblem(seed, GraphGenerator.VERSION));
    }

    /** Mutable builder for commands; defaults form a valid one-round Guided Mode command. */
    static final class Input {
        String title = "Game";
        String description;
        Difficulty difficulty = Difficulty.EASY;
        GameMode mode = GameMode.GUIDED;
        boolean penalties;
        boolean spectating;
        List<RoundInput> rounds = List.of(previewRound(1));

        GameConfigurationCommand command() {
            return new GameConfigurationCommand(title, description, difficulty, mode, penalties, spectating, rounds);
        }
    }

    /** Always reports {@link #NOW} and counts how often the time was read. */
    static final class CountingClock extends Clock {
        int reads;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(NOW, zone);
        }

        @Override
        public Instant instant() {
            reads++;
            return NOW;
        }
    }
}
