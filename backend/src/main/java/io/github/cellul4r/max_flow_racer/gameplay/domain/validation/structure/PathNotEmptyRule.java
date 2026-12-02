package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import java.util.Optional;

/** The path must contain at least one residual edge. */
final class PathNotEmptyRule implements MoveRule {
    @Override
    public Optional<String> violation(MoveContext context) {
        return context.move().path().isEmpty()
                ? Optional.of("Select a path from S to T.")
                : Optional.empty();
    }
}
