## Rule Engine

[![CI/CD Pipeline](https://github.com/ab-sandbox/mephi-rule-engine/actions/workflows/ci-cd.yml/badge.svg?branch=main)](https://github.com/ab-sandbox/mephi-rule-engine/actions/workflows/ci-cd.yml)
![Java](https://img.shields.io/badge/Java-21-orange)
![ANTLR4](https://img.shields.io/badge/ANTLR-4.13.2-blue)
![Maven](https://img.shields.io/badge/Build-Maven-C71A36)
![Docker](https://img.shields.io/badge/Docker-supported-2496ED)

A lightweight DSL-based business rule engine built with Java 21 and ANTLR4, featuring a custom abstract syntax tree, an
expression interpreter, and an automated cross-platform CI/CD pipeline.

### Overview

Rule Engine separates business decision logic from application code. Rules are expressed in a dedicated textual language
and evaluated against structured JSON data to produce a set of decisions, such as discounts, delivery costs, customer
classifications, and order approval flags.

The project combines language implementation with software delivery automation: from grammar generation and static
analysis to verified distributions and container images.

### Features

- Declarative, named business rules with conditional assignments.
- Nested property access and numeric, string, and boolean literals.
- Logical expressions with operator precedence, grouping, and short-circuit evaluation.
- Custom AST based on Java records and sealed interfaces.
- Deterministic rule execution against an isolated input context.
- Structured JSON output and explicit CLI exit codes.
- Build-time version metadata and standalone rule syntax validation.
- Optional execution tracing for matching and non-matching rules.
- Executable fat JAR and multistage Docker-based execution.
- Container vulnerability scanning, CycloneDX SBOM, and a security quality gate.
- Cross-platform CI, automated quality gates, and tag-driven release publishing.

### Quick Start

#### Build from source

Requirements: JDK 21 and Maven. Docker is optional.

```bash
git clone https://github.com/ab-sandbox/mephi-rule-engine.git
cd mephi-rule-engine
mvn clean verify
```

Run the executable JAR:

```bash
java -jar target/rule-engine.jar examples/discount.rules examples/context.json
```

Display usage information:

```bash
java -jar target/rule-engine.jar --help
```

#### CLI commands

```bash
java -jar target/rule-engine.jar --version
java -jar target/rule-engine.jar validate examples/discount.rules
java -jar target/rule-engine.jar examples/discount.rules examples/context.json --explain
```

Validation parses the rule source without loading a JSON context or evaluating conditions.
The optional `--explain` flag adds a `trace` array to the normal JSON result, recording each rule in declaration order,
its match status, and its assignment (or `null` for a non-matching rule). It preserves the normal execution result,
including assignments overwritten by later rules. It does not provide operand-level diagnostics.

#### Run with Docker

Requirements: Docker with BuildKit. No local JDK or Maven installation is required.
Build and run the image directly from source:

```bash
docker build -t rule-engine:local .
docker run --rm rule-engine:local
```

The default container command evaluates the bundled example. To use external rule and context files (POSIX shell):

```bash
docker run --rm \
  -v "$PWD/examples:/data:ro" \
  rule-engine:local \
  /data/discount.rules /data/context.json
```

The [multistage Dockerfile](Dockerfile) builds and verifies the application using Maven and JDK 21 in a dedicated
build stage. The runtime stage uses Eclipse Temurin 21 JRE, copies only the executable JAR and examples, and runs as
UID/GID `10001:10001`. Maven, the compiler, and application sources are excluded from the runtime image.
The BuildKit cache mount reuses Maven dependencies between builds on the same builder; CI also exports image layer
cache to GitHub Actions. The `.dockerignore` limits the build context to required inputs.

```bash
docker run --rm rule-engine:local --version
docker run --rm rule-engine:local validate examples/discount.rules
docker run --rm rule-engine:local examples/discount.rules examples/context.json --explain
```

#### Run a published image

After release `v1.1.0` is published and the package is publicly accessible:

```bash
docker pull ghcr.io/ab-sandbox/mephi-rule-engine:1.1.0
docker run --rm ghcr.io/ab-sandbox/mephi-rule-engine:1.1.0
docker run --rm ghcr.io/ab-sandbox/mephi-rule-engine:1.1.0 --version
```

Private packages require authentication to GHCR.

### Rule Language

A program consists of one or more named rules. Each rule contains a condition and a single assignment.

```text
rule "Standard discount" {
    when customer.age >= 18
    then discount = 5
}

rule "Premium discount" {
    when customer.age >= 18
        and customer.premium == true
    then discount = 15
}

rule "Free delivery" {
    when order.total >= 5000
    then delivery = 0
}
```

A corresponding JSON context:

```json
{
  "customer": {
    "age": 25,
    "premium": true
  },
  "order": {
    "total": 15000.99
  }
}
```

Evaluating these three rules produces:

```json
{
  "matchedRules": [
    "Standard discount",
    "Premium discount",
    "Free delivery"
  ],
  "values": {
    "discount": 15,
    "delivery": 0
  }
}
```

The bundled [rules](examples/discount.rules) and [context](examples/context.json) additionally demonstrate customer
status and order approval.

#### Language reference

| Construct                     | Syntax / behavior                                       |
|-------------------------------|---------------------------------------------------------|
| Rule                          | `rule "Name" { when condition then assignment }`        |
| Property                      | `customer.address.city`                                 |
| Numeric comparison            | `==`, `!=`, `>`, `>=`, `<`, `<=`                        |
| String and boolean comparison | `==`, `!=`                                              |
| Logical operators             | `not`, `and`, `or` (highest to lowest precedence)       |
| Grouping                      | `(condition)`                                           |
| Literals                      | Decimal numbers, double-quoted strings, `true`, `false` |
| Assignment                    | `discount = 15`                                         |
| Comment                       | `// single-line comment`                                |

Strings support escaped double quotes and backslashes. Comparisons are type-strict; unsupported comparisons, missing
properties, and incompatible values raise evaluation errors.

#### Execution semantics

- Rules are evaluated once, in declaration order.
- Every matching rule contributes its name and assignment to the result.
- If multiple matching rules assign the same property, the last assignment wins.
- Assignments do not modify the input context or influence subsequent conditions.
- Dotted assignment paths are represented as flat output keys.
- Evaluation stops on an error; there is no implicit type coercion or rule chaining.

### Application Architecture

```mermaid
flowchart TD
    DSL[Rule source] --> Lexer[ANTLR Lexer]
    Lexer --> Parser[ANTLR Parser]
    Parser --> Tree[Parse tree]
    Tree --> Builder[AstBuilder / Visitor]
    Builder --> AST[Custom AST]
    JSON[JSON input] --> Loader[JsonContextLoader / Jackson]
    Loader --> Context[EvaluationContext]
    AST --> Engine[RuleEngine]
    Context --> Engine
    Engine --> Evaluator[ExpressionEvaluator]
    Engine --> Literal[LiteralEvaluator]
    Evaluator --> Engine
    Literal --> Engine
    Engine --> Result[ExecutionResult]
    Result --> CLI[CLI / JSON output]
    Engine --> Trace[Optional rule execution trace]
    Trace --> CLI
```

| Component | Responsibility                                                       |
|-----------|----------------------------------------------------------------------|
| `grammar` | Separate ANTLR lexer and parser grammars                             |
| `parser`  | Syntax diagnostics, parsing facade, parse-tree-to-AST transformation |
| `ast`     | Immutable language model using records and sealed interfaces         |
| `runtime` | Context resolution, expression evaluation, rule execution            |
| `json`    | JSON deserialization and numeric precision preservation              |
| `cli`     | File-based input, JSON output, error reporting and exit codes        |

#### Design decisions

- **Parser-independent runtime:** ANTLR types remain outside the AST and evaluation layers. The generated parse tree is
  transformed through the Visitor pattern.
- **Explicit language model:** sealed interfaces and pattern matching switches provide exhaustive handling of expression
  and literal variants.
- **Decimal arithmetic:** numeric comparisons use `BigDecimal`; JSON integers and decimals are loaded using `BigInteger`
  and `BigDecimal` respectively.
- **Context isolation:** nested maps and lists are recursively copied into unmodifiable collections, preventing
  mutations of JSON-compatible input structures from affecting execution.
- **Separate results:** output values and matched rule names are collected independently of the input context.
- **Optional tracing:** normal and traced execution share the same evaluation path; trace records preserve rule order
  and intermediate assignments without changing the execution result.
- **Reusable program:** parsed rules can be evaluated against different contexts without parsing the source again.
- **Deliberate scope:** a single-pass interpreter, not a forward-chaining inference engine; no rule agenda, priorities,
  or working-memory updates.

#### CLI exit codes

| Code | Meaning                              |
|------|--------------------------------------|
| `0`  | Success, help, version or validation |
| `2`  | Invalid arguments or path            |
| `3`  | Rule syntax error                    |
| `4`  | Rule evaluation error                |
| `5`  | I/O or JSON processing error         |

Successful rule execution writes JSON to standard output; help, version and validation commands produce text.
Error diagnostics are sent to standard error.

### Project Structure

```text
mephi-rule-engine/
├── .github/
│   ├── actions/build-summary/
│   │   ├── action.yml
│   │   └── summary.py
│   └── workflows/
│       ├── ci-cd.yml
│       ├── build.yml
│       ├── distribution.yml
│       ├── release.yml
│       ├── docker.yml
│       └── docker-verify.yml
├── config/
│   ├── checkstyle/checkstyle.xml
│   └── spotbugs/exclude.xml
├── examples/
│   ├── discount.rules
│   └── context.json
├── src/
│   ├── main/
│   │   ├── antlr4/dev/abykov/rules/grammar/
│   │   ├── resources/version.properties
│   │   └── java/dev/abykov/rules/
│   │       ├── ast/
│   │       ├── cli/
│   │       ├── json/
│   │       ├── parser/
│   │       └── runtime/
│   └── test/java/dev/abykov/rules/
├── .dockerignore
├── Dockerfile
├── CHANGELOG.md
└── pom.xml
```

### CI/CD Pipeline

The [main workflow](.github/workflows/ci-cd.yml) orchestrates five reusable workflows using GitHub-hosted runners.

```mermaid
flowchart TD
    Trigger[Push / Pull request / Manual dispatch] --> Build
    subgraph Build[Build and test matrix]
        U[Ubuntu]
        W[Windows]
        M[macOS]
    end
    Build --> Distribution[Package distribution]
    Build --> Docker[Multistage Docker build and smoke tests]
    Docker --> Scan[Trivy scan and CycloneDX SBOM]
    Scan --> Gate{Security quality gate}
    Gate -->|Fail| Stop[Save reports and stop publication]
    Gate -->|Pass| Reports[Upload security reports]
    Reports --> Tag{Version tag push?}
    Tag -->|No| Skip[Skip publication]
    Tag -->|Yes| Registry[Publish to GHCR]
    Registry --> Verify[Pull and verify on fresh runner]
    Verify --> Release[Publish GitHub Release]
    Distribution --> Release
```

#### Workflow responsibilities

| Workflow                                                   | Responsibility                                                                          |
|------------------------------------------------------------|-----------------------------------------------------------------------------------------|
| [`ci-cd.yml`](.github/workflows/ci-cd.yml)                 | Triggers, job dependencies, permissions, concurrency control                            |
| [`build.yml`](.github/workflows/build.yml)                 | OS matrix, Maven cache, build, tests, quality gates, JAR smoke tests, reports           |
| [`distribution.yml`](.github/workflows/distribution.yml)   | Reuse Ubuntu JAR, package examples, verify checksums and extracted distribution         |
| [`docker.yml`](.github/workflows/docker.yml)               | Multistage build, layer cache, smoke tests, Trivy, SBOM, security gate, GHCR publishing |
| [`docker-verify.yml`](.github/workflows/docker-verify.yml) | Pull published image, inspect digest references, verify version and execution           |
| [`release.yml`](.github/workflows/release.yml)             | Verify archive checksum and publish release assets using GitHub CLI                     |

The pipeline runs on pushes to `main`, pushes of `v*` tags, pull requests targeting `main`, and manual dispatch.
Superseded runs for the same workflow and ref are cancelled. Distribution and Docker jobs run independently after the
entire build matrix succeeds.

The distribution stage reuses the tested Ubuntu JAR. The Docker stage builds and verifies the application independently
inside the multistage Dockerfile. The same locally tested and scanned image is tagged and pushed without rebuilding.
On version tag pushes, the release job waits for both the distribution and the post-publication image verification.
Publication to GHCR and GitHub Releases is sequential, not an atomic transaction.

#### Quality gates

All quality checks are integrated into the Maven lifecycle and executed by `mvn clean verify`.

| Tool       | Purpose                  | Policy                                                    |
|------------|--------------------------|-----------------------------------------------------------|
| JUnit 5    | Automated tests          | Tests must pass                                           |
| JaCoCo     | Code coverage            | At least 90% line and 80% branch coverage                 |
| Checkstyle | Source code style        | Fail on configured violations                             |
| SpotBugs   | Static bytecode analysis | Maximum effort, medium threshold, fail on detected issues |

ANTLR-generated code is excluded from JaCoCo and SpotBugs; Checkstyle targets handwritten main and test sources.

The [custom composite action](.github/actions/build-summary/action.yml) runs
a [Python script](.github/actions/build-summary/summary.py) that aggregates test results, coverage, Checkstyle and
SpotBugs findings, environment information, Maven cache hits, and artifact size into GitHub job summaries.

#### Container security and software supply chain

Trivy 0.77.0 scans the runtime image for known vulnerabilities in operating-system packages and detected application
components. The Docker workflow generates a full vulnerability report and a CycloneDX JSON Software Bill of Materials
(SBOM), then applies a blocking security quality gate.

| Check                 | Policy                                                                                           |
|-----------------------|--------------------------------------------------------------------------------------------------|
| Vulnerability report  | Report all detected severities, including findings without available fixes                       |
| SBOM                  | Inventory detected components, versions, dependency relationships and available license metadata |
| Security quality gate | Fail on HIGH or CRITICAL findings with available fixes                                           |

The `docker-security-reports` workflow artifact contains `vulnerabilities.json` and `sbom.cdx.json`. Upload is attempted
even when the security gate fails. The policy does not guarantee an absence of vulnerabilities: unfixed findings and
lower severities remain visible in the full report, and component and license detection may be incomplete.

During development of v1.1.0, upgrading Jackson from 2.18.3 to 2.18.12 reduced detected JAR vulnerability findings
from 17 to zero in local scans. The gate rejected the previous image with eight HIGH findings and accepted the updated
image. These results reflect the scanner database at the time of testing.

#### Testing and reports

The current implementation contains 110 JUnit tests across nine test classes, covering grammar, AST, parser diagnostics,
context isolation, evaluation, rule execution, JSON loading, and CLI behavior.

In addition, CI smoke-tests executable JARs on all three operating systems, the extracted distribution, and the Docker
image. Docker smoke tests verify default execution, help, version, standalone validation and execution tracing.

Local reports are available under:

| Report     | Location                        |
|------------|---------------------------------|
| Surefire   | `target/surefire-reports/`      |
| JaCoCo     | `target/site/jacoco/index.html` |
| Checkstyle | `target/checkstyle-result.xml`  |
| SpotBugs   | `target/spotbugsXml.xml`        |

The latest execution results are available in [GitHub Actions](https://github.com/ab-sandbox/mephi-rule-engine/actions).

#### Build artifacts

Successful runs provide executable JARs and quality reports for Ubuntu, Windows, and macOS, a verified ZIP distribution,
a Docker build record, and container security reports. Existing build artifacts use a 14-day retention period;
security reports use the configured GitHub Actions default retention.

The distribution contains:

```text
rule-engine.zip
├── rule-engine.jar
├── SHA256SUMS
└── examples/
    ├── discount.rules
    └── context.json
```

A separate `rule-engine.zip.sha256` file verifies the archive itself. On systems with GNU coreutils:

```bash
sha256sum -c rule-engine.zip.sha256
unzip rule-engine.zip -d rule-engine
cd rule-engine
sha256sum -c SHA256SUMS
java -jar rule-engine.jar examples/discount.rules examples/context.json
```

### Release Process

Release publishing is configured to run when a version tag is pushed. Before tagging, set the Maven project version
to the corresponding release version (without `-SNAPSHOT`), verify the changes, and merge them into `main`.
For example, to initiate release `v1.1.0` from the release commit:

```bash
git tag -a v1.1.0 -m "Release v1.1.0"
git push origin v1.1.0
```

The publishing workflows are configured to:

1. Publish the tested Docker image to `ghcr.io/ab-sandbox/mephi-rule-engine` using version and commit metadata.
2. Pull the versioned image on a separate runner, inspect its registry digest references, and verify its version,
   default execution and execution trace.
3. After successful image and distribution verification, attach `rule-engine.zip` and `rule-engine.zip.sha256` to
   a [GitHub release](https://github.com/ab-sandbox/mephi-rule-engine/releases).

See [CHANGELOG.md](CHANGELOG.md) for release history.

Publishing uses the built-in `GITHUB_TOKEN`, with write permissions scoped to the relevant publishing jobs. No personal
access token or self-hosted runner is required. The current container workflow builds for Linux AMD64.

### Technology Stack

| Area                    | Technologies                                                       |
|-------------------------|--------------------------------------------------------------------|
| Language and runtime    | Java 21, Eclipse Temurin                                           |
| Language implementation | ANTLR 4.13.2, Visitor, custom AST                                  |
| JSON                    | Jackson 2.18.12                                                    |
| Build and packaging     | Maven, Maven Shade Plugin                                          |
| Testing and quality     | JUnit 5, JaCoCo, Checkstyle, SpotBugs                              |
| Automation              | GitHub Actions, reusable workflows, composite actions, Python 3.12 |
| Containerization        | Docker, Buildx, BuildKit, GHCR                                     |
| Supply chain security   | Trivy 0.77.0, CycloneDX, OCI metadata                              |

### Educational Context

Developed as a coursework project for the Software Development master's program at MEPhI, as part of the course on
software development pipelines.

The project demonstrates the design of a domain-specific language and its integration into an automated software build,
verification, packaging, and delivery process.
