# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project follows [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.1.0] - 2026-12-03

### Added

- Build-time application version metadata and the `--version` CLI option.
- Standalone rule syntax validation with the `validate` command.
- Optional rule execution tracing through `--explain`, including non-matching rules and overwritten assignments.
- Trivy vulnerability scanning and CycloneDX SBOM generation with downloadable security reports.
- A blocking security quality gate for HIGH and CRITICAL vulnerabilities with available fixes.
- Post-publication verification of the versioned GHCR image on a separate runner.

### Changed

- Replaced the prebuilt-JAR Docker build with a self-contained multistage Maven build and JRE runtime stage.
- Restricted the Docker build context and added BuildKit Maven dependency caching.
- Enhanced OCI image metadata and CI diagnostics.
- Expanded Docker smoke tests and increased the automated test suite to 110 tests.
- Made GitHub Release publication depend on distribution and published-image verification.

### Security

- Upgraded Jackson from 2.18.3 to 2.18.12 to address reported CVEs.
- Local Trivy scans detected 17 JAR vulnerability findings before the update and none after it.

## [1.0.0]

### Added

- Initial DSL grammar, custom AST, parser and single-pass rule interpreter.
- JSON evaluation context, CLI, executable JAR and example rules.
- Cross-platform CI, Maven quality gates, ZIP distribution, checksums and tag-driven release publishing.
- Docker-based execution and GHCR publishing workflow.

[Unreleased]: https://github.com/ab-sandbox/mephi-rule-engine/compare/v1.1.0...HEAD

[1.1.0]: https://github.com/ab-sandbox/mephi-rule-engine/compare/v1.0.0...v1.1.0
