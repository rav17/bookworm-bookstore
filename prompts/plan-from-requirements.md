# Review Requirements and Create an Implementation Plan

## Context

- Requirements document: `<path or link>`
- Workspace rules to follow: `<for example, CLAUDE.md, copilot-instructions.md, constitution>`
- Today's date: `<YYYY-MM-DD>`
- Target OS/environment: `<for example, Windows, local-only>`
- Output files: `<for example, docs/engineering-standards.md and docs/solution-plan.md>`

## Task

Review the requirements and produce an implementation plan and coding-standards
document. Do not write application code, install software, initialize Git, or
publish anything without my approval.

## Steps

1. **Read workspace rules first**
   - Follow the repository's existing development process and approval gates.
   - Identify conflicts between the requirements and existing project principles.
     Propose a resolution; do not silently change project rules or the technology
     stack.

2. **Analyse the requirements**
   - Read every relevant page, slide, diagram, screenshot, and wireframe in the
     requirements document.
   - Summarise goals, users, scope, non-goals, constraints, and acceptance
     criteria.
   - Create a requirements register with stable IDs, priority (MVP/Should/Could),
     and a source reference for each requirement.
   - List contradictions, gaps, assumptions, and sensitive-data or security
     risks separately. Recommend resolutions, but do not silently decide
     ambiguous product behaviour. Ask me about decisions that materially affect
     the architecture or scope.

3. **Record the environment baseline (read-only)**
   - Report relevant installed and missing tools and their versions.
   - Check available disk space if the plan may require installations.
   - Recommend setup steps for missing tools, but do not install them yet.

4. **Research the technologies**
   - Identify every language, framework, platform, service, and major library
     named in the requirements or needed for a proposed component.
   - Use official or primary documentation. Fetch the live sources; do not rely
     only on remembered guidance.
   - Verify current versions and compatibility as of the date above. Explain
     version-dependent claims and incompatibilities.
   - For each technology, cover relevant project structure and coding
     conventions, security practices, idiomatic design principles and patterns,
     testing, observability, deployment, and pitfalls or deprecated approaches.
   - For multi-layer systems, research each layer independently where useful.
   - Cite the exact source URL for each substantive claim. Mark findings
     `[Verified]`, `[Inferred]`, or `[Unverified]`; identify inaccessible or dead
     sources rather than filling gaps from memory.

5. **Create the requested documents**
   - **Engineering standards:** verified stack baseline, architecture and coding
     rules, security guidance, testing strategy, known pitfalls, and a concise
     checklist that can be reused when generating code and reviewing feature
     plans.
   - **Solution plan:** requirements register, inconsistencies and open
     decisions, proposed architecture and component responsibilities, key
     interfaces/data models, phased roadmap with dependencies, acceptance-test
     traceability, quality gates, risks, and a clear statement of what approval
     authorises.
   - Keep recommendations distinct from requirements. State alternatives and
     rationale for significant choices. Link the plan and standards to each other.

6. **Review and approval gate**
   - Before proceeding to implementation or other gated work, present the scope
     and decisions, links to the artifacts, a concise change summary, checks
     actually run (separately from items only inspected), unresolved risks and
     questions, and what my approval authorises.
   - Use the available structured question/approval mechanism when supported.
     Wait for explicit approval. After approval, record the accepted decisions
     and any changes in the plan.

7. **After approval**
   - Propose setup, repository changes, and the next feature/specification work
     as separate steps, following the project's workflow and approval gates.
   - Do not assume plan approval also authorises installs, Git initialization,
     publishing, deployment, or application-code changes.

## Rules for later code generation

- Follow the approved plan, project rules, and researched standards. Surface
  and record deviations instead of silently diverging.
- Never hard-code secrets. Validate untrusted input, enforce authorization at
  the appropriate boundaries, and use least privilege.
- Keep code modular, maintainable, testable, and consistent with the project's
  established conventions; avoid abstractions that do not solve a real need.
- Add focused tests for new or changed behaviour. Run the relevant existing
  lint, build, type-check, and test commands, and report actual results.
- Keep requirements traceability and project documentation in sync as the
  solution evolves.
