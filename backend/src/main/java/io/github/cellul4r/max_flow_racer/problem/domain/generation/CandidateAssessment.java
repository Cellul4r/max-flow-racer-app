package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.CancellationCertificate;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAnalysis;

record CandidateAssessment(ReferenceAnalysis analysis, Optional<CancellationCertificate> certificate) {
}
