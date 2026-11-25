package io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway;

import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.NewProblem;
import io.github.cellul4r.max_flow_racer.gameconfiguration.application.gateway.ConfigurationToSave.RetainedProblem;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ConfigurationToSaveTest {

    @Test
    void rejectsNewProblemsWithoutGeneratedData() {
        assertThrows(IllegalArgumentException.class, () -> new NewProblem(null));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void rejectsRetainedProblemsWithoutPositiveIds(long problemId) {
        assertThrows(IllegalArgumentException.class, () -> new RetainedProblem(problemId));
    }
}
