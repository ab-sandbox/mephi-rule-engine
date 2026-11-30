package dev.abykov.rules.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static dev.abykov.rules.cli.RuleEngineCli.*;
import static org.junit.jupiter.api.Assertions.*;

class RuleEngineCliTest {

    private final RuleEngineCli cli = new RuleEngineCli();
    private final ObjectMapper mapper = new ObjectMapper();

    private final ByteArrayOutputStream stdout =
            new ByteArrayOutputStream();

    private final ByteArrayOutputStream stderr =
            new ByteArrayOutputStream();

    @TempDir
    Path tempDir;

    private Path rulesFile;
    private Path contextFile;

    @BeforeEach
    void setUp() throws IOException {
        rulesFile = tempDir.resolve("discount.rules");
        contextFile = tempDir.resolve("context.json");

        Files.writeString(rulesFile, """
                rule "Premium discount" {
                    when customer.premium == true
                    then discount = 15
                }
                """);

        Files.writeString(contextFile, """
                {
                  "customer": {
                    "premium": true
                  }
                }
                """);
    }

    @Test
    void shouldExecuteRulesFromFiles() throws IOException {
        assertEquals(EXIT_SUCCESS, executeFiles());

        var result = mapper.readTree(output());

        assertEquals(
                "Premium discount",
                result.path("matchedRules").get(0).asText()
        );

        assertEquals(
                15,
                result.path("values").path("discount").asInt()
        );

        assertTrue(errors().isEmpty());

        System.out.println(output());
    }

    @Test
    void shouldPrintHelp() {
        assertEquals(EXIT_SUCCESS, run("--help"));

        assertTrue(output().contains("Usage:"));
        assertTrue(errors().isEmpty());
    }

    @Test
    void shouldRejectMissingArguments() {
        assertEquals(EXIT_INVALID_ARGUMENTS, run());

        assertTrue(errors().contains("Usage:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldReportSyntaxError() throws IOException {
        Files.writeString(rulesFile, """
                rule "Invalid" {
                    then discount = 15
                }
                """);

        assertEquals(EXIT_SYNTAX_ERROR, executeFiles());

        assertTrue(errors().contains("Syntax error:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldReportEvaluationError() throws IOException {
        Files.writeString(contextFile, "{}");

        assertEquals(EXIT_EVALUATION_ERROR, executeFiles());

        assertTrue(errors().contains("Evaluation error:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldReportMalformedJson() throws IOException {
        Files.writeString(contextFile, "{invalid}");

        assertEquals(EXIT_IO_ERROR, executeFiles());

        assertTrue(errors().contains("I/O error:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldReportMissingFile() throws IOException {
        Files.delete(rulesFile);

        assertEquals(EXIT_IO_ERROR, executeFiles());

        assertTrue(errors().contains("I/O error:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldPreserveExitCodeContract() {
        assertAll(
                () -> assertEquals(0, EXIT_SUCCESS),
                () -> assertEquals(2, EXIT_INVALID_ARGUMENTS),
                () -> assertEquals(3, EXIT_SYNTAX_ERROR),
                () -> assertEquals(4, EXIT_EVALUATION_ERROR),
                () -> assertEquals(5, EXIT_IO_ERROR)
        );
    }

    @Test
    void shouldPrintVersion() throws IOException {
        assertEquals(EXIT_SUCCESS, run("--version"));

        assertEquals(
                "Rule Engine " + ApplicationVersion.getVersion(),
                output().strip()
        );

        assertTrue(errors().isEmpty());
    }

    @Test
    void shouldLoadResolvedApplicationVersion() throws IOException {
        String version = ApplicationVersion.getVersion();

        assertTrue(
                version.matches("\\d+\\.\\d+\\.\\d+(-SNAPSHOT)?")
        );
    }

    @Test
    void shouldValidateRules() {
        assertEquals(
                EXIT_SUCCESS,
                run("validate", rulesFile.toString())
        );

        assertTrue(output().contains("Validation successful."));
        assertTrue(output().contains("Rules parsed: 1"));
        assertTrue(errors().isEmpty());
    }

    @Test
    void shouldRejectInvalidRulesDuringValidation() throws IOException {
        Files.writeString(rulesFile, """
                rule "Invalid" {
                    then discount = 15
                }
                """);

        assertEquals(
                EXIT_SYNTAX_ERROR,
                run("validate", rulesFile.toString())
        );

        assertTrue(errors().contains("Syntax error:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldReportMissingValidationFile() throws IOException {
        Files.delete(rulesFile);

        assertEquals(
                EXIT_IO_ERROR,
                run("validate", rulesFile.toString())
        );

        assertTrue(errors().contains("I/O error:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldRejectMissingValidationArgument() {
        assertEquals(
                EXIT_INVALID_ARGUMENTS,
                run("validate")
        );

        assertTrue(errors().contains("Usage:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldRejectExtraValidationArguments() {
        assertEquals(
                EXIT_INVALID_ARGUMENTS,
                run("validate", rulesFile.toString(), "extra")
        );

        assertTrue(errors().contains("Usage:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldRejectInvalidValidationPath() {
        assertEquals(
                EXIT_INVALID_ARGUMENTS,
                run("validate", "invalid\0path")
        );

        assertTrue(errors().contains("Invalid path:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldValidateRulesWithoutExecutionContext() throws IOException {
        Files.delete(contextFile);

        assertEquals(
                EXIT_SUCCESS,
                run("validate", rulesFile.toString())
        );

        assertTrue(output().contains("Validation successful."));
        assertTrue(errors().isEmpty());
    }

    @Test
    void shouldExplainRuleExecution() throws IOException {
        assertEquals(
                EXIT_SUCCESS,
                run(
                        rulesFile.toString(),
                        contextFile.toString(),
                        "--explain"
                )
        );

        JsonNode result = mapper.readTree(output());

        assertEquals(
                "Premium discount",
                result.path("matchedRules").get(0).asText()
        );

        assertEquals(
                15,
                result.path("values").path("discount").asInt()
        );

        JsonNode trace = result.path("trace");

        assertTrue(trace.isArray());
        assertEquals(1, trace.size());

        JsonNode event = trace.get(0);

        assertEquals(
                "Premium discount",
                event.path("ruleName").asText()
        );

        assertTrue(event.path("matched").asBoolean());

        assertEquals(
                "discount",
                event.path("assignment").path("property").asText()
        );

        assertEquals(
                15,
                event.path("assignment").path("value").asInt()
        );

        assertTrue(errors().isEmpty());
    }

    @Test
    void shouldExplainNonMatchingRule() throws IOException {
        Files.writeString(contextFile, """
                {
                  "customer": {
                    "premium": false
                  }
                }
                """);

        assertEquals(
                EXIT_SUCCESS,
                run(
                        rulesFile.toString(),
                        contextFile.toString(),
                        "--explain"
                )
        );

        JsonNode result = mapper.readTree(output());

        assertTrue(result.path("matchedRules").isEmpty());
        assertTrue(result.path("values").isEmpty());

        JsonNode trace = result.path("trace");

        assertEquals(1, trace.size());

        JsonNode event = trace.get(0);

        assertFalse(event.path("matched").asBoolean());
        assertTrue(event.path("assignment").isNull());

        assertTrue(errors().isEmpty());
    }

    @Test
    void shouldNotIncludeTraceByDefault() throws IOException {
        assertEquals(EXIT_SUCCESS, executeFiles());

        JsonNode result = mapper.readTree(output());

        assertFalse(result.has("trace"));
        assertEquals(2, result.size());
    }

    @Test
    void shouldRejectUnknownExecutionOption() {
        assertEquals(
                EXIT_INVALID_ARGUMENTS,
                run(
                        rulesFile.toString(),
                        contextFile.toString(),
                        "--unknown"
                )
        );

        assertTrue(errors().contains("Usage:"));
        assertTrue(output().isEmpty());
    }

    @Test
    void shouldReportEvaluationErrorInExplainMode() throws IOException {
        Files.writeString(contextFile, "{}");

        assertEquals(
                EXIT_EVALUATION_ERROR,
                run(
                        rulesFile.toString(),
                        contextFile.toString(),
                        "--explain"
                )
        );

        assertTrue(errors().contains("Evaluation error:"));
        assertTrue(output().isEmpty());
    }

    private int executeFiles() {
        return run(
                rulesFile.toString(),
                contextFile.toString()
        );
    }

    private int run(String... args) {
        try (var out = new PrintStream(
                stdout, true, StandardCharsets.UTF_8);
             var err = new PrintStream(
                     stderr, true, StandardCharsets.UTF_8)) {

            return cli.run(args, out, err);
        }
    }

    private String output() {
        return stdout.toString(StandardCharsets.UTF_8);
    }

    private String errors() {
        return stderr.toString(StandardCharsets.UTF_8);
    }
}
