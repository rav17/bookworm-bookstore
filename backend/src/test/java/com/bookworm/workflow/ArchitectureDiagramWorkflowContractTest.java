package com.bookworm.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Static contract checks for the architecture-diagram agent workflow: the shared
 * workflow instructions and the lifecycle handoff sections installed into the
 * converge and bug-test instruction copies. These verify instruction text only;
 * they are not proof that an agent actually performs the handoff.
 */
class ArchitectureDiagramWorkflowContractTest {

    private static final Path WORKFLOW =
            Path.of("..", ".specify", "templates", "architecture-diagrams", "workflow.md");

    private static final List<Path> CONVERGE_COPIES = List.of(
            Path.of("..", ".github", "skills", "speckit-converge", "SKILL.md"),
            Path.of("..", ".claude", "skills", "speckit-converge", "SKILL.md"));

    private static final List<Path> BUG_TEST_COPIES = List.of(
            Path.of("..", ".specify", "extensions", "bug", "commands", "speckit.bug.test.md"),
            Path.of("..", ".github", "skills", "speckit-bug-test", "SKILL.md"),
            Path.of("..", ".claude", "skills", "speckit-bug-test", "SKILL.md"));

    @Test
    @DisplayName("workflow supports solution-wide and feature-scoped requests and bounds the current state")
    void workflowScopes() {
        String workflow = normalized(WORKFLOW);
        assertThat(workflow)
                .contains("solution-wide scope")
                .contains("docs/architecture/solution/current/")
                .contains("feature-scoped")
                .contains("Unimplemented features must not appear in the current-state baseline");
    }

    @Test
    @DisplayName("completed features update the canonical baseline without duplicating or accepting unrelated views")
    void sharedBaselineMaintenance() {
        String policy = normalized(section(
                read(WORKFLOW), "## Maintain the shared solution baseline", "\n## "));
        assertThat(policy)
                .contains("one canonical current-state solution diagram set")
                .contains("Feature scope selects the change to assess, not a new copy")
                .contains("feature/bug-to-view mapping")
                .contains("Preserve stable cell IDs")
                .contains("unrelated views and elements")
                .contains("only changed views as awaiting acceptance")
                .contains("do not overwrite, move, or delete existing diagrams without approval");
    }

    @Test
    @DisplayName("the portable prompt embeds the installed workflow without drift")
    void portablePromptMatchesWorkflow() {
        String prompt = read(Path.of("..", "prompts", "architecture-diagram.md"));
        String fence = "```markdown\n";
        String template = section(
                prompt, fence + "# Architecture diagrams from Spec Kit requirements", "\n```");
        assertThat(template).as("embedded workflow in reusable prompt").isNotNull();
        assertThat(template.substring(fence.length()).strip()).isEqualTo(read(WORKFLOW).strip());
    }

    @Test
    @DisplayName("assessment mode is read-only and diagram writes need separate approval")
    void assessmentIsReadOnly() {
        String workflow = normalized(WORKFLOW);
        assertThat(workflow)
                .contains("strictly read-only: do not create or alter diagrams")
                .contains("If approval is declined or no impact is found, "
                        + "leave diagrams and approval records unchanged")
                .contains("A separate explicit diagram-stage approval is required "
                        + "before any diagram or index write")
                .contains("Approval to create a stage does not by itself accept");
    }

    @Test
    @DisplayName("workflow reports evidence gaps and separates structural, rendering, and interactive checks")
    void evidenceAndValidationReporting() {
        String workflow = normalized(WORKFLOW);
        assertThat(workflow)
                .contains("missing or conflicting evidence")
                .contains("When evidence is missing or conflicting, report the limitation")
                .contains("Report structural checks, rendering checks, and interactive checks separately");
    }

    @Test
    @DisplayName("the assessment section requires a complete impact proposal and reconciliation")
    void assessmentSectionContents() {
        String section = normalized(section(read(WORKFLOW), "## Assess completed changes", "\n## "));
        assertThat(section)
                .contains("affected views")
                .contains("evidence")
                .contains("changes")
                .contains("validation actually performed")
                .contains("omissions")
                .contains("unresolved risks")
                .contains("what approval authorizes")
                .contains("reconciliation and re-review");
    }

    @Test
    @DisplayName("every converge copy hands off to architecture-diagrams on converged only")
    void convergeHandoffs() {
        for (Path copy : CONVERGE_COPIES) {
            String handoff = section(read(copy), "### Architecture impact handoff", "\n### ");
            assertThat(handoff).as("handoff section in %s", copy).isNotNull();
            assertThat(normalized(handoff))
                    .as("handoff contract in %s", copy)
                    .contains("`architecture-diagrams`")
                    .contains("assessment-only mode")
                    .contains("`converged` outcome and resolved feature directory")
                    .contains("For `tasks_appended`, explicitly report that the "
                            + "architecture assessment is skipped");
        }
    }

    @Test
    @DisplayName("every bug-test copy hands off to architecture-diagrams on verified only")
    void bugTestHandoffs() {
        for (Path copy : BUG_TEST_COPIES) {
            String handoff = section(read(copy), "## Architecture impact handoff", "\n## ");
            assertThat(handoff).as("handoff section in %s", copy).isNotNull();
            assertThat(normalized(handoff))
                    .as("handoff contract in %s", copy)
                    .contains("`architecture-diagrams`")
                    .contains("assessment-only mode")
                    .contains("`verified` result, resolved bug slug")
                    .contains("For `partial`, `failed`, or missing reports, explicitly report "
                            + "that the architecture assessment is skipped");
        }
    }

    @Test
    @DisplayName("handoff text is identical across converge copies and across bug-test copies")
    void handoffTextsAreConsistent() {
        List<String> converge = CONVERGE_COPIES.stream()
                .map(copy -> section(read(copy), "### Architecture impact handoff", "\n### "))
                .toList();
        assertThat(converge).doesNotContainNull();
        assertThat(converge).as("converge handoff copies drifted apart")
                .allMatch(converge.get(0)::equals);

        List<String> bug = BUG_TEST_COPIES.stream()
                .map(copy -> section(read(copy), "## Architecture impact handoff", "\n## "))
                .toList();
        assertThat(bug).doesNotContainNull();
        assertThat(bug).as("bug-test handoff copies drifted apart from the extension source")
                .allMatch(bug.get(0)::equals);
    }

    private static String read(Path path) {
        try {
            return Files.readString(path).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + path.toAbsolutePath().normalize(), e);
        }
    }

    private static String normalized(Path path) {
        return normalized(read(path));
    }

    /** Collapses all whitespace so phrases can be matched across wrapped lines. */
    private static String normalized(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ");
    }

    /** Returns the section starting at {@code heading} up to the next {@code nextMarker}, or null. */
    private static String section(String text, String heading, String nextMarker) {
        int start = text.indexOf(heading);
        if (start < 0) {
            return null;
        }
        int end = text.indexOf(nextMarker, start + heading.length());
        return end < 0 ? text.substring(start) : text.substring(start, end);
    }
}
