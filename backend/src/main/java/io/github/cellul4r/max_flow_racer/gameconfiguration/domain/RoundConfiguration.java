package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

/** A complete round identified within its configuration by its round number. */
public record RoundConfiguration(
        long configurationId,
        int roundNumber,
        long problemId,
        int timeLimitMinutes) {

    public RoundConfiguration {
        if (configurationId <= 0) {
            throw new IllegalArgumentException("Configuration ID must be positive");
        }
        if (roundNumber < 1 || roundNumber > 3) {
            throw new IllegalArgumentException("Round number must be between 1 and 3");
        }
        if (problemId <= 0) {
            throw new IllegalArgumentException("Problem ID must be positive");
        }
        if (timeLimitMinutes <= 0) {
            throw new IllegalArgumentException("Round time limit must be positive minutes");
        }
    }
}
