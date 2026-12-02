package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided;

/** The three steps of the move editor, so a message can link to the step to fix ("Go to step 2"). */
public enum MoveStage {
    PATH,
    BOTTLENECK,
    RESIDUALS
}
