package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "graph_nodes")
public class GraphNodeEntity {
    @EmbeddedId
    private GraphNodeId id;
    @Column(nullable = false)
    private int nodeOrder;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NodeRole role;

    @MapsId("problemId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_id", nullable = false)
    private GraphProblemEntity problem;

    protected GraphNodeEntity() {
    }

    GraphNodeEntity(GraphProblemEntity problem, long nodeKey, int nodeOrder, NodeRole role) {
        // @MapsId copies the problem's generated ID into the key when persisted.
        this.id = new GraphNodeId(0, nodeKey);
        this.problem = problem;
        this.nodeOrder = nodeOrder;
        this.role = role;
    }

    public long getNodeKey() {
        return id.getNodeKey();
    }

    public NodeRole getRole() {
        return role;
    }
}
