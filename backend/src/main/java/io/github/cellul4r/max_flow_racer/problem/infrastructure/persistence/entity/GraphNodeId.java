package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class GraphNodeId implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    @Column(name = "problem_id")
    private long problemId;
    @Column(name = "node_key")
    private long nodeKey;

    protected GraphNodeId() {
    }

    public GraphNodeId(long problemId, long nodeKey) {
        this.problemId = problemId;
        this.nodeKey = nodeKey;
    }

    public long getNodeKey() {
        return nodeKey;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof GraphNodeId that)) {
            return false;
        }

        return problemId == that.problemId && nodeKey == that.nodeKey;
    }

    @Override
    public int hashCode() {
        return Objects.hash(problemId, nodeKey);
    }
}
