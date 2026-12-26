package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.CancellationCertificate;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAnalysis;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.CancellationPolicy;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.GenerationSettings;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;

import java.util.Optional;

/** Backend-only result; reference solutions must be mapped out of any future player DTO. */
public record GeneratedProblem(
        FlowNetwork graph,
        Difficulty difficulty,
        GenerationSettings settings,
        GenerationProvenance provenance,
        ReferenceAnalysis referenceAnalysis,
        Optional<CancellationCertificate> cancellationCertificate) {
    public GeneratedProblem {
        if (graph == null || difficulty == null || settings == null || provenance == null
                || referenceAnalysis == null || cancellationCertificate == null) {
            throw new IllegalArgumentException("Generated problem fields must not be null");
        }
        if (!settings.equals(difficulty.settings())) {
            throw new IllegalArgumentException("Generated settings must match the difficulty preset");
        }
        if ((settings.cancellationPolicy() == CancellationPolicy.CERTIFIED_TRAP)
                != cancellationCertificate.isPresent()) {
            throw new IllegalArgumentException("A cancellation certificate is required exactly for Hard");
        }
    }
}
