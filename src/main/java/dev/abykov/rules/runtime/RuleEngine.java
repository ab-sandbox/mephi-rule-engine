package dev.abykov.rules.runtime;

import dev.abykov.rules.ast.Assignment;
import dev.abykov.rules.ast.Program;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.function.Consumer;

public final class RuleEngine {

    private final ExpressionEvaluator expressionEvaluator;
    private final LiteralEvaluator literalEvaluator;

    public RuleEngine() {
        this.expressionEvaluator = new ExpressionEvaluator();
        this.literalEvaluator = new LiteralEvaluator();
    }

    public ExecutionResult execute(
            Program program,
            EvaluationContext context)
    {
        return executeInternal(program, context, null);
    }

    public TracedExecutionResult executeWithTrace(
            Program program,
            EvaluationContext context
    ) {
        var trace = new ArrayList<RuleTrace>();

        ExecutionResult result = executeInternal(
                program,
                context,
                trace::add
        );

        return new TracedExecutionResult(result, trace);
    }

    private ExecutionResult executeInternal(
            Program program,
            EvaluationContext context,
            Consumer<RuleTrace> traceConsumer
    ) {
        Objects.requireNonNull(program);
        Objects.requireNonNull(context);

        var matchedRules = new ArrayList<String>();
        var values = new LinkedHashMap<String, Object>();

        for (var rule : program.rules()) {
            boolean matched = expressionEvaluator.evaluate(
                    rule.condition(), context
            );

            if (!matched) {
                if (traceConsumer != null) {
                    traceConsumer.accept(
                            new RuleTrace(
                                    rule.name(),
                                    false,
                                    null
                            )
                    );
                }

                continue;
            }

            Assignment assignment = rule.assignment();

            String property = String.join(
                    ".",
                    assignment.property().path()
            );

            Object value = literalEvaluator.evaluate(
                    assignment.literal()
            );

            matchedRules.add(rule.name());
            values.put(property, value);

            if (traceConsumer != null) {
                traceConsumer.accept(
                        new RuleTrace(
                                rule.name(),
                                true,
                                new AssignmentTrace(
                                        property,
                                        value
                                )
                        )
                );
            }
        }

        return new ExecutionResult(
                matchedRules,
                values
        );
    }
}
