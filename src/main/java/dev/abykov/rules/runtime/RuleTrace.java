package dev.abykov.rules.runtime;

public record RuleTrace(
        String ruleName,
        boolean matched,
        AssignmentTrace assignment) {
}
