package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class GraphEdgeId implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    @Column(name = "problem_id")
    private long problemId;
    @Column(name = "edge_key")
    private long edgeKey;

    protected GraphEdgeId() {
    }

    public GraphEdgeId(long problemId, long edgeKey) {
        this.problemId = problemId;
        this.edgeKey = edgeKey;
    }

    public long getEdgeKey() {
        return edgeKey;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof GraphEdgeId that)) {
            return false;
        }
        return problemId == that.problemId && edgeKey == that.edgeKey;
    }

    @Override
    public int hashCode() {
        return Objects.hash(problemId, edgeKey);
    }
}
