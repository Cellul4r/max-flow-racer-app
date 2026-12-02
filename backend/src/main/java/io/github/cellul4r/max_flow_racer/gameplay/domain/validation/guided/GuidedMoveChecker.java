package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

import java.util.List;
import java.util.Optional;

/**
 * Runs the Guided Mode correctness rules in editor order (path, bottleneck,
 * residual edits) and reports the first problem. Package-private: the only
 * way in is {@link GuidedMoveValidation}, which runs the structure check first,
 * as these rules require. A new Guided check is a new rule in the list.
 */
final class GuidedMoveChecker {
    private static final List<GuidedMoveRule> RULES = List.of(
            new PositiveCapacityPathRule(),
            new ExactBottleneckRule(),
            new ExactEditsRule());

    void check(GuidedMoveContext context) {
        for (GuidedMoveRule rule : RULES) {
            Optional<IncorrectMove> violation = rule.violation(context);
            if (violation.isPresent()) {
                throw new IncorrectMoveException(violation.get());
            }
        }
    }
}
