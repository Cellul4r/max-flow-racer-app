package io.github.cellul4r.max_flow_racer.gameconfiguration.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.ExistingProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.GameConfigurationCommand.PreviewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.NewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.ProblemToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RetainedProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RoundToSave;
import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.GraphGenerator;

/**
 * Turns a validated command into the snapshot a gateway persists: previewed
 * selections are regenerated server-side, existing ones are retained by ID.
 */
public final class ConfigurationSnapshotFactory {
    private final GraphGenerator graphGenerator;

    public ConfigurationSnapshotFactory(GraphGenerator graphGenerator) {
        if (graphGenerator == null) {
            throw new IllegalArgumentException("Graph generator must not be null");
        }
        this.graphGenerator = graphGenerator;
    }

    /** Generates every previewed problem; generator failures propagate unchanged. */
    public List<RoundToSave> prepareRounds(GameConfigurationCommand command) {
        var rounds = new ArrayList<RoundToSave>();
        for (var round : command.rounds()) {
            ProblemToSave problem = switch (round.problemSelection()) {
                case ExistingProblem existing -> new RetainedProblem(existing.problemId());
                case PreviewProblem preview -> new NewProblem(
                        graphGenerator.generate(command.difficulty(), preview.requestedSeed()));
            };
            rounds.add(new RoundToSave(round.roundNumber(), round.timeLimitMinutes(), problem));
        }
        return List.copyOf(rounds);
    }

    public ConfigurationToSave assemble(long ownerId, GameConfigurationCommand command, long revision,
            Instant createdAt, Instant updatedAt, List<RoundToSave> rounds) {
        return new ConfigurationToSave(ownerId, command.toSettings(), revision, createdAt, updatedAt,
                new RoundSchedule<>(rounds));
    }
}
