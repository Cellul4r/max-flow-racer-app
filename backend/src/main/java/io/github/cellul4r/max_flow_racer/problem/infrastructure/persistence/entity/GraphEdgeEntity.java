package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "graph_edges")
public class GraphEdgeEntity {
    @EmbeddedId
    private GraphEdgeId id;
    @Column(nullable = false)
    private int edgeOrder;
    @Column(name = "from_node_key", nullable = false)
    private long fromNodeKey;
    @Column(name = "to_node_key", nullable = false)
    private long toNodeKey;
    @Column(nullable = false)
    private int capacity;

    @MapsId("problemId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_id", nullable = false)
    private GraphProblemEntity problem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumns({
            @JoinColumn(name = "problem_id", referencedColumnName = "problem_id", insertable = false, updatable = false),
            @JoinColumn(name = "from_node_key", referencedColumnName = "node_key", insertable = false, updatable = false)
    })
    private GraphNodeEntity fromNode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumns({
            @JoinColumn(name = "problem_id", referencedColumnName = "problem_id", insertable = false, updatable = false),
            @JoinColumn(name = "to_node_key", referencedColumnName = "node_key", insertable = false, updatable = false)
    })
    private GraphNodeEntity toNode;

    protected GraphEdgeEntity() {
    }

    GraphEdgeEntity(GraphProblemEntity problem, long edgeKey, int edgeOrder, GraphNodeEntity fromNode,
            GraphNodeEntity toNode, int capacity) {
        // @MapsId copies the problem's generated ID into the key when persisted.
        this.id = new GraphEdgeId(0, edgeKey);
        this.problem = problem;
        this.edgeOrder = edgeOrder;
        this.fromNode = fromNode;
        this.toNode = toNode;
        this.fromNodeKey = fromNode.getNodeKey();
        this.toNodeKey = toNode.getNodeKey();
        this.capacity = capacity;
    }

    public long getEdgeKey() {
        return id.getEdgeKey();
    }

    /** Read from the plain key column, so the endpoint node entity is not loaded. */
    public long getFromNodeKey() {
        return fromNodeKey;
    }

    /** Read from the plain key column, so the endpoint node entity is not loaded. */
    public long getToNodeKey() {
        return toNodeKey;
    }

    public int getCapacity() {
        return capacity;
    }
}
