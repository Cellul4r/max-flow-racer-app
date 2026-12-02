package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import java.util.Locale;

/**
 * Structural bounds for numbers a player types. 9,999 is far above any correct
 * value (generated edge capacities are at most 20), so "too large" never hints
 * at the right answer in Challenge Mode. Agreed by the owner on 2026-12-01.
 */
public final class MoveLimits {
    public static final int MAX_ENTERED_VALUE = 9_999;

    /** The limit as players read it, e.g. "9,999". */
    static final String MAX_ENTERED_VALUE_TEXT = String.format(Locale.ROOT, "%,d", MAX_ENTERED_VALUE);

    private MoveLimits() {
    }
}
