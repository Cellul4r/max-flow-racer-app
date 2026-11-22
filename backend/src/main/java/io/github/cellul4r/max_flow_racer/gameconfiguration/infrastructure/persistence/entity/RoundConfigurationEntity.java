package io.github.cellul4r.max_flow_racer.gameconfiguration.infrastructure.persistence.entity;

import io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity.GraphProblemEntity;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "round_configurations")
public class RoundConfigurationEntity {
    @EmbeddedId
    private RoundConfigurationId id;
    @Column(name = "problem_id", nullable = false)
    private long problemId;
    @Column(nullable = false)
    private int timeLimitMinutes;

    @MapsId("configurationId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "configuration_id", nullable = false)
    private GameConfigurationEntity configuration;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_id", referencedColumnName = "id", nullable = false, insertable = false, updatable = false)
    private GraphProblemEntity problem;

    protected RoundConfigurationEntity() {
    }

    RoundConfigurationEntity(GameConfigurationEntity configuration, int roundNumber, long problemId,
            int timeLimitMinutes) {
        // @MapsId copies the configuration's generated ID into the key when persisted.
        this.id = new RoundConfigurationId(0, roundNumber);
        this.configuration = configuration;
        this.problemId = problemId;
        this.timeLimitMinutes = timeLimitMinutes;
    }

    void update(long problemId, int timeLimitMinutes) {
        this.problemId = problemId;
        this.timeLimitMinutes = timeLimitMinutes;
    }

    public int getRoundNumber() {
        return id.getRoundNumber();
    }

    public long getProblemId() {
        return problemId;
    }

    public int getTimeLimitMinutes() {
        return timeLimitMinutes;
    }
}
