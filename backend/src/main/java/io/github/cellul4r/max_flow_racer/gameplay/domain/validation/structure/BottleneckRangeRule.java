package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import java.util.Optional;

/** The bottleneck must be a whole number from 1 to {@link MoveLimits#MAX_ENTERED_VALUE}. */
final class BottleneckRangeRule implements MoveRule {
    @Override
    public Optional<String> violation(MoveContext context) {
        int bottleneck = context.move().bottleneck();
        return bottleneck >= 1 && bottleneck <= MoveLimits.MAX_ENTERED_VALUE
                ? Optional.empty()
                : Optional.of("The bottleneck must be a whole number from 1 to "
                        + MoveLimits.MAX_ENTERED_VALUE_TEXT + ".");
    }
}
