package io.github.cellul4r.max_flow_racer.problem.domain.generation;

import java.util.Optional;

record CandidateAssessment(ReferenceAnalysis analysis, Optional<CancellationCertificate> certificate) {
}
