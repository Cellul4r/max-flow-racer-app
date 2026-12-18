package io.github.cellul4r.max_flow_racer.gameplay.infrastructure.persistence.entity;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One accepted action and its reply, kept so a retry gets the same reply
 * (FR-111, NFR-012). Each fact is stored once: the payload only holds what no
 * other row does (a MoveToStep's target, a final answer); a Submit's move is
 * its step row. A history action's reply is the resulting revision and head,
 * a final answer's the resulting revision, status, and failed part. Insert
 * only.
 */
@Entity
@Table(name = "attempt_commands")
public class AttemptCommandEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(nullable = false, updatable = false)
    private long attemptId;
    @Column(nullable = false, updatable = false)
    private UUID clientActionId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private CommandType commandType;
    @Column(nullable = false, updatable = false)
    private long expectedRevision;
    @Column(nullable = false, updatable = false)
    private long resultingRevision;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(updatable = false)
    private String commandPayload;
    @Column(updatable = false)
    private Integer replyHeadStepNumber;
    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private AttemptStatus finalStatus;
    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private FinalAnswerFailure failedPart;
    @Column(nullable = false, updatable = false)
    private Instant acceptedAt;

    protected AttemptCommandEntity() {
    }

    public AttemptCommandEntity(long attemptId, UUID clientActionId, CommandType commandType, long expectedRevision,
            long resultingRevision, String commandPayload, Integer replyHeadStepNumber, AttemptStatus finalStatus,
            FinalAnswerFailure failedPart, Instant acceptedAt) {
        this.attemptId = attemptId;
        this.clientActionId = clientActionId;
        this.commandType = commandType;
        this.expectedRevision = expectedRevision;
        this.resultingRevision = resultingRevision;
        this.commandPayload = commandPayload;
        this.replyHeadStepNumber = replyHeadStepNumber;
        this.finalStatus = finalStatus;
        this.failedPart = failedPart;
        this.acceptedAt = acceptedAt;
    }

    public long getId() {
        return id;
    }

    public long getAttemptId() {
        return attemptId;
    }

    public UUID getClientActionId() {
        return clientActionId;
    }

    public CommandType getCommandType() {
        return commandType;
    }

    public long getExpectedRevision() {
        return expectedRevision;
    }

    public long getResultingRevision() {
        return resultingRevision;
    }

    public String getCommandPayload() {
        return commandPayload;
    }

    public Integer getReplyHeadStepNumber() {
        return replyHeadStepNumber;
    }

    public AttemptStatus getFinalStatus() {
        return finalStatus;
    }

    public FinalAnswerFailure getFailedPart() {
        return failedPart;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }
}
