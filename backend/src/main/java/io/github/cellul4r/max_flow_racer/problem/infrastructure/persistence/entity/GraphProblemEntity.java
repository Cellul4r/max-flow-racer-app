package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity;

import java.time.Instant;

import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.Difficulty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "graph_problems")
public class GraphProblemEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(nullable = false, updatable = false)
    private long ownerUserId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Difficulty difficulty;
    @Column(nullable = false)
    private long generationSeed;
    @Column(nullable = false)
    private String generatorVersion;
    @Column(nullable = false)
    private long referenceMaxFlow;
    @Generated(event = EventType.INSERT)
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

}
