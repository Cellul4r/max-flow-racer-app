package io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class RoundConfigurationId implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    @Column(name = "configuration_id")
    private long configurationId;
    @Column(name = "round_number")
    private int roundNumber;

    protected RoundConfigurationId() {
    }

    public RoundConfigurationId(long configurationId, int roundNumber) {
        this.configurationId = configurationId;
        this.roundNumber = roundNumber;
    }

    public long getConfigurationId() {
        return configurationId;
    }

    public int getRoundNumber() {
        return roundNumber;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof RoundConfigurationId that)) {
            return false;
        }
        return configurationId == that.configurationId && roundNumber == that.roundNumber;
    }

    @Override
    public int hashCode() {
        return Objects.hash(configurationId, roundNumber);
    }
}
