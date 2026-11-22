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
}
