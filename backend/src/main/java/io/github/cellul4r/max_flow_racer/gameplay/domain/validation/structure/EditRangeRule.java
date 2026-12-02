package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import java.util.Optional;

/** Each edited capacity must be a whole number from 0 to {@link MoveLimits#MAX_ENTERED_VALUE}. */
final class EditRangeRule implements MoveRule {
    @Override
    public Optional<String> violation(MoveContext context) {
        return context.move().edits().stream()
                .filter(edit -> edit.capacity() < 0 || edit.capacity() > MoveLimits.MAX_ENTERED_VALUE)
                .findFirst()
                .map(edit -> context.names().describe(edit.residualEdge())
                        + " must be a whole number from 0 to " + MoveLimits.MAX_ENTERED_VALUE_TEXT + ".");
    }
}
