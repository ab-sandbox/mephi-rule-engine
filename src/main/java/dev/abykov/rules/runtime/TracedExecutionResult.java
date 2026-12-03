package dev.abykov.rules.runtime;

import java.util.List;

public record TracedExecutionResult(
        ExecutionResult result,
        List<RuleTrace> trace) {

    public TracedExecutionResult {
        trace = List.copyOf(trace);
    }
}
