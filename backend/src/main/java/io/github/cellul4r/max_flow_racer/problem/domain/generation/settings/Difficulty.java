package io.github.cellul4r.max_flow_racer.problem.domain.generation.settings;

public enum Difficulty {
    EASY(new GenerationSettings(5, 6, 1, 9, 2, 3, CancellationPolicy.REFERENCE_FORWARD_ONLY)),
    MEDIUM(new GenerationSettings(7, 10, 1, 15, 3, 5, CancellationPolicy.OPTIONAL)),
    HARD(new GenerationSettings(9, 15, 1, 20, 4, 6, CancellationPolicy.CERTIFIED_TRAP));

    private final GenerationSettings settings;

    Difficulty(GenerationSettings settings) {
        this.settings = settings;
    }

    public GenerationSettings settings() {
        return settings;
    }
}
