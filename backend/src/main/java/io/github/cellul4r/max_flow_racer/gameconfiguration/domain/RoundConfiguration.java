package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

/**
 * A saved round, identified within its configuration by its round number.
 * Numbering and time-limit rules belong to the {@link RoundSchedule} that
 * holds it; the checks here guard technical integrity only.
 */
public record RoundConfiguration(
        long configurationId,
        int roundNumber,
        long problemId,
        int timeLimitMinutes) implements ScheduledRound {

    public RoundConfiguration {
        if (configurationId <= 0) {
            throw new IllegalArgumentException("Configuration ID must be positive");
        }
        if (problemId <= 0) {
            throw new IllegalArgumentException("Problem ID must be positive");
        }
    }
}
