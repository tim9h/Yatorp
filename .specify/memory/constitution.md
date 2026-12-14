# YATORP Constitution

## Core Principles

### I. Code Quality and Correctness
Production code MUST have clear responsibilities, explicit contracts, and deliberate error handling.
Validate untrusted or externally sourced data at system boundaries. Do not suppress errors or use
success-shaped fallbacks that hide invalid state. Changes MUST pass the project's configured build,
formatting, lint, and static-analysis checks.

### II. Tests as Required Evidence
Behavior changes MUST be accompanied by focused automated tests that verify externally observable
behavior, important edge cases, and regressions. Use unit tests for isolated logic and integration
tests where correctness depends on component boundaries, I/O, or framework behavior. Tests MUST be
repeatable and MUST pass before a change is considered complete; a defect fix MUST include a
regression test unless the behavior cannot reasonably be tested, in which case the reason MUST be
recorded with the change.

### III. Maintainability and Simplicity
Prefer cohesive, readable designs and the simplest implementation that meets requirements. Avoid
duplicated logic, unnecessary abstractions, and dependencies without a clear benefit. Public
contracts and non-obvious decisions MUST be documented. Refactoring MUST preserve behavior unless
an intentional behavior change is specified and tested.

### IV. Performance and Memory Efficiency
Performance and low memory use are core quality requirements. Implementations MUST avoid
unnecessary copying, allocation, and retention of data; processing of large inputs MUST use bounded
memory where practical. Changes with material performance or memory impact MUST be measured against
representative workloads, with relevant throughput or latency and peak-memory results recorded.
Feature specifications MUST define resource budgets when those behaviors are material, and changes
MUST meet those budgets or document and obtain approval for an exception.

### V. Modern Java and Stable Technology
YATORP MUST target Java 27 and use modern Java language and library features when they improve
correctness, clarity, or efficiency. Use `var` for local variables when the initializer makes the
type clear; use an explicit type when it improves comprehension. Production code MUST prefer
standard, non-preview Java features. Preview or incubator features require explicit approval and a
documented justification. Dependencies and build tools MUST be kept on current stable versions
compatible with the project target, with new dependencies justified by their value and cost.

### VI. Platform Independence
Core parsing and domain behavior MUST be operating-system independent and MUST NOT rely on
Windows-only APIs, shell commands, path syntax, line endings, or filesystem case behavior. Use
Java's platform-neutral APIs for paths, files, and process boundaries. Any necessary
platform-specific integration MUST be isolated behind a narrow interface and MUST NOT make core
functionality unavailable on another supported platform. The project maintains a documented
platform matrix that includes Windows and at least one non-Windows operating system.

## Technology and Resource Constraints

- Java 27 is the project source and runtime target; builds and automated checks MUST use a JDK
  capable of compiling and testing that target.
- Core build and test checks MUST run on every operating system in the documented platform matrix.
  Cross-platform behavior MUST be verified without assuming a particular path separator, newline
  convention, default shell, or filesystem case-sensitivity.
- Performance-sensitive work MUST use representative inputs and record its baseline and outcome.
  Measurements MUST include peak memory when memory use is relevant; benchmark results MUST be
  interpreted alongside correctness and maintainability.
- Resource budgets and input-size assumptions MUST be stated in feature specifications when they
  materially affect performance, memory use, or scalability.
- New dependencies, framework upgrades, and language features MUST remain compatible with the
  target and MUST not introduce disproportionate runtime, memory, or maintenance costs.

## Development Workflow and Quality Gates

- Before implementation, identify affected contracts, edge cases, and any relevant performance or
  memory budgets, as well as any platform-specific behavior.
- Before completion, run the focused tests and project build checks relevant to the change; run
  broader checks when shared contracts or cross-component behavior are affected. Cross-platform
  changes MUST be validated across the documented platform matrix.
- Review changes for correctness, test quality, readability, dependency impact, performance, and
  memory behavior. Record any approved exception to this constitution and its rationale in the
  change review.
- Update directly affected documentation when behavior, public contracts, or operational
  constraints change.

## Governance

This constitution governs project design and implementation decisions. Amendments MUST be proposed
with their rationale and impact, reviewed alongside affected project guidance, and recorded in
version control. Any exception MUST be explicit, scoped, justified, and approved in the change
review; it MUST NOT silently weaken a principle.

Versioning follows semantic versioning: MAJOR for backward-incompatible governance changes or
principle removals/redefinitions; MINOR for new principles or materially expanded requirements;
PATCH for clarifications and non-semantic wording changes. Every implementation review MUST check
compliance with these principles and the quality gates. Conflicts or exceptions MUST be called out
and resolved before merge.

**Version**: 1.1.0 | **Ratified**: TODO(RATIFICATION_DATE): Original adoption date unknown | **Last Amended**: 2026-12-14
