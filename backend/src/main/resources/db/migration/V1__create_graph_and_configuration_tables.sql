CREATE TABLE graph_problems (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_user_id BIGINT NOT NULL,
    difficulty TEXT NOT NULL,
    generation_seed BIGINT NOT NULL,
    generator_version TEXT NOT NULL,
    reference_max_flow BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT graph_problems_positive_id CHECK (id > 0),
    CONSTRAINT graph_problems_positive_owner CHECK (owner_user_id > 0),
    CONSTRAINT graph_problems_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    CONSTRAINT graph_problems_generator_version CHECK (btrim(generator_version) <> ''),
    CONSTRAINT graph_problems_reference_max_flow CHECK (reference_max_flow >= 0)
);

-- Owner-scoped problem lookups, including a future per-owner problem library.
CREATE INDEX graph_problems_owner_idx ON graph_problems (owner_user_id, difficulty);

CREATE TABLE graph_nodes (
    problem_id BIGINT NOT NULL,
    node_key BIGINT NOT NULL,
    node_order INTEGER NOT NULL,
    role TEXT NOT NULL,
    PRIMARY KEY (problem_id, node_key),
    CONSTRAINT graph_nodes_positive_key CHECK (node_key > 0),
    CONSTRAINT graph_nodes_positive_order CHECK (node_order > 0),
    CONSTRAINT graph_nodes_role CHECK (role IN ('SOURCE', 'SINK', 'INTERNAL')),
    CONSTRAINT graph_nodes_order_unique UNIQUE (problem_id, node_order),
    CONSTRAINT graph_nodes_problem_fk FOREIGN KEY (problem_id)
        REFERENCES graph_problems (id) ON DELETE RESTRICT
);

-- Enforces at most one of each terminal; complete graphs are validated in Java.
CREATE UNIQUE INDEX graph_nodes_terminal_unique ON graph_nodes (problem_id, role)
    WHERE role IN ('SOURCE', 'SINK');

CREATE TABLE graph_edges (
    problem_id BIGINT NOT NULL,
    edge_key BIGINT NOT NULL,
    edge_order INTEGER NOT NULL,
    from_node_key BIGINT NOT NULL,
    to_node_key BIGINT NOT NULL,
    capacity INTEGER NOT NULL,
    PRIMARY KEY (problem_id, edge_key),
    CONSTRAINT graph_edges_positive_key CHECK (edge_key > 0),
    CONSTRAINT graph_edges_positive_order CHECK (edge_order > 0),
    CONSTRAINT graph_edges_positive_capacity CHECK (capacity > 0),
    CONSTRAINT graph_edges_no_self_loop CHECK (from_node_key <> to_node_key),
    CONSTRAINT graph_edges_order_unique UNIQUE (problem_id, edge_order),
    CONSTRAINT graph_edges_connection_unique UNIQUE (problem_id, from_node_key, to_node_key),
    CONSTRAINT graph_edges_problem_fk FOREIGN KEY (problem_id)
        REFERENCES graph_problems (id) ON DELETE RESTRICT,
    CONSTRAINT graph_edges_from_node_fk FOREIGN KEY (problem_id, from_node_key)
        REFERENCES graph_nodes (problem_id, node_key) ON DELETE RESTRICT,
    CONSTRAINT graph_edges_to_node_fk FOREIGN KEY (problem_id, to_node_key)
        REFERENCES graph_nodes (problem_id, node_key) ON DELETE RESTRICT
);

CREATE INDEX graph_edges_target_idx ON graph_edges (problem_id, to_node_key);

CREATE TABLE game_configurations (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_user_id BIGINT NOT NULL,
    title TEXT NOT NULL,
    description TEXT,
    difficulty TEXT NOT NULL,
    mode TEXT NOT NULL,
    penalties_enabled BOOLEAN NOT NULL,
    spectating_enabled BOOLEAN NOT NULL,
    revision BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT game_configurations_positive_id CHECK (id > 0),
    CONSTRAINT game_configurations_positive_owner CHECK (owner_user_id > 0),
    CONSTRAINT game_configurations_title CHECK (btrim(title) <> ''),
    CONSTRAINT game_configurations_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    CONSTRAINT game_configurations_mode CHECK (mode IN ('GUIDED', 'CHALLENGE')),
    CONSTRAINT game_configurations_revision CHECK (revision >= 0),
    CONSTRAINT game_configurations_timestamps CHECK (updated_at >= created_at),
    CONSTRAINT game_configurations_penalties CHECK (mode = 'CHALLENGE' OR NOT penalties_enabled)
);

CREATE INDEX game_configurations_owner_idx ON game_configurations (owner_user_id);

CREATE TABLE round_configurations (
    configuration_id BIGINT NOT NULL,
    round_number INTEGER NOT NULL,
    problem_id BIGINT NOT NULL,
    time_limit_minutes INTEGER NOT NULL,
    PRIMARY KEY (configuration_id, round_number),
    CONSTRAINT round_configurations_number CHECK (round_number BETWEEN 1 AND 3),
    CONSTRAINT round_configurations_time_limit CHECK (time_limit_minutes > 0),
    CONSTRAINT round_configurations_configuration_fk FOREIGN KEY (configuration_id)
        REFERENCES game_configurations (id) ON DELETE CASCADE,
    CONSTRAINT round_configurations_problem_fk FOREIGN KEY (problem_id)
        REFERENCES graph_problems (id) ON DELETE RESTRICT
);

CREATE INDEX round_configurations_problem_idx ON round_configurations (problem_id);
