package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity;

import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One move as the player typed it, saved for good: the path, the bottleneck,
 * and the edits as JSON text, written and read by {@code AttemptJson}. No
 * snapshot is stored; loading rebuilds it from the moves. Insert only: every
 * column is fixed once written (NFR-017).
 */
@Entity
@Table(name = "augmentation_steps")
public class AugmentationStepEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(nullable = false, updatable = false)
    private long attemptId;
    @Column(nullable = false, updatable = false)
    private int stepNumber;
    @Column(updatable = false)
    private Integer parentStepNumber;
    @Column(nullable = false, updatable = false)
    private UUID clientActionId;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false)
    private String path;
    @Column(nullable = false, updatable = false)
    private int bottleneck;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false)
    private String edits;

    protected AugmentationStepEntity() {
    }

    public AugmentationStepEntity(long attemptId, int stepNumber, Integer parentStepNumber, UUID clientActionId,
            String path, int bottleneck, String edits) {
        this.attemptId = attemptId;
        this.stepNumber = stepNumber;
        this.parentStepNumber = parentStepNumber;
        this.clientActionId = clientActionId;
        this.path = path;
        this.bottleneck = bottleneck;
        this.edits = edits;
    }

    public long getId() {
        return id;
    }

    public long getAttemptId() {
        return attemptId;
    }

    public int getStepNumber() {
        return stepNumber;
    }

    public Integer getParentStepNumber() {
        return parentStepNumber;
    }

    public UUID getClientActionId() {
        return clientActionId;
    }

    public String getPath() {
        return path;
    }

    public int getBottleneck() {
        return bottleneck;
    }

    public String getEdits() {
        return edits;
    }
}
