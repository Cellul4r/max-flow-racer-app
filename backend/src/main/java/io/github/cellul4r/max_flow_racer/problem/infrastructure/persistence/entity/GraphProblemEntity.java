package io.github.cellul4r.max_flow_racer.problem.infrastructure.persistence.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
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

    @OneToMany(mappedBy = "problem", cascade = CascadeType.PERSIST)
    @OrderBy("nodeOrder")
    private List<GraphNodeEntity> nodes = new ArrayList<>();
    @OneToMany(mappedBy = "problem", cascade = CascadeType.PERSIST)
    @OrderBy("edgeOrder")
    private List<GraphEdgeEntity> edges = new ArrayList<>();

    protected GraphProblemEntity() {
    }

    public GraphProblemEntity(long ownerUserId, Difficulty difficulty, long generationSeed,
            String generatorVersion, long referenceMaxFlow) {
        this.ownerUserId = ownerUserId;
        this.difficulty = difficulty;
        this.generationSeed = generationSeed;
        this.generatorVersion = generatorVersion;
        this.referenceMaxFlow = referenceMaxFlow;
    }

    public void addNode(long nodeKey, int nodeOrder, NodeRole role) {
        nodes.add(new GraphNodeEntity(this, nodeKey, nodeOrder, role));
    }

    /**
     * Adds an edge between nodes already added to this problem. Edges must
     * reference their endpoint entities: Hibernate cascades {@code edges} before
     * {@code nodes}, and these non-optional references make it defer each edge
     * insert until its nodes are inserted, satisfying the endpoint foreign keys.
     */
    public void addEdge(long edgeKey, int edgeOrder, long fromNodeKey, long toNodeKey, int capacity) {
        edges.add(new GraphEdgeEntity(this, edgeKey, edgeOrder, node(fromNodeKey), node(toNodeKey), capacity));
    }

    private GraphNodeEntity node(long nodeKey) {
        return nodes.stream()
                .filter(node -> node.getNodeKey() == nodeKey)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Edge endpoint must be an added node: " + nodeKey));
    }

    public long getId() {
        return id;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public long getGenerationSeed() {
        return generationSeed;
    }

    public String getGeneratorVersion() {
        return generatorVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** In stored node order; lazy, so read inside the loading transaction. */
    public List<GraphNodeEntity> getNodes() {
        return Collections.unmodifiableList(nodes);
    }

    /** In stored edge order; lazy, so read inside the loading transaction. */
    public List<GraphEdgeEntity> getEdges() {
        return Collections.unmodifiableList(edges);
    }
}
