package io.github.cellul4r.max_flow_racer.problem.application.gateway;

/**
 * The saved-problem reads, combined so one adapter implements them all while
 * each caller depends only on the role it uses (interface segregation).
 */
public interface ProblemRepository extends LoadProblemGateway, LoadProblemGraphGateway {
}
