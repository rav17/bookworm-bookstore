# Bug Assessment: Testcontainers Cannot Reach Podman on Windows

- **Slug**: testcontainers-podman-connection
- **Created**: 2026-12-05
- **Source**: pasted text and session diagnostics
- **Verdict**: valid
- **Severity**: medium

## Report (verbatim or summarized)

The user requested a fix for PostgreSQL/Testcontainers tests that fail while Podman itself is running and accessible through its native CLI.

## Symptom

`podman info` succeeds and the Podman machine reports `running`, but `CartMigrationTest` fails in `ContainerRuntimeGuard` because Testcontainers cannot reach a Docker-compatible API pipe. Supplying the repository-documented process-local `DOCKER_HOST` and socket override did not resolve it.

## Reproduction

1. From `backend/`, run `podman info --format '{{.Version.Version}}'`; it returns `6.1.4`.
2. Run `podman machine inspect`; it reports `State: running`, a `PodmanPipe` at `\\.\pipe\podman-machine-default`, and an API socket path under the user temp directory.
3. Run `.\mvnw.cmd -B -ntp -o '-Dtest=CartMigrationTest' test`; the class fails before any migration scenario runs with `The pipe has been ended`.
4. Repeat with process-local `DOCKER_HOST=npipe:////./pipe/docker_engine` and `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`; failure persists.
5. `podman ps` returns success and no running containers. The inspected Podman API socket path does not currently exist.

## Suspected Code Paths

- `backend/src/test/java/com/bookworm/support/ContainerRuntimeGuard.java:23` — checks Testcontainers availability before database-backed classes run and deliberately fails if unavailable.
- `backend/src/test/java/com/bookworm/cart/CartMigrationTest.java:25` — registers the guard; its migration scenarios never begin until runtime detection succeeds.
- `backend/src/test/java/com/bookworm/support/TestDatabases.java:48` — starts PostgreSQL through Testcontainers once the guarded tests execute.
- `docs/runbook.md:98-99` and `specs/001-platform-foundation/quickstart.md:101-102` — document the Windows Podman/Testcontainers connection checks and require approval before disruptive machine repair.
- User-level `%USERPROFILE%\.testcontainers.properties` — pins `NpipeSocketClientProviderStrategy`; the failed runs report that Testcontainers tries `npipe://localhost:2375`.

## Root Cause Hypothesis

The Windows Docker-compatible API forwarding endpoint is not serving requests, despite the Podman SSH-backed CLI working. `podman machine inspect` identifies the expected Podman API socket path, but that path is absent, and both configured Testcontainers access and the repository-documented environment override fail with a closed pipe. Confidence is high that API forwarding is the immediate blocker; the underlying reason for the missing endpoint is not established. The previously documented AF_UNIX bind conflict has not been observed in this incident.

## Proposed Remediation

**Preferred**: Restore the Podman machine's Docker-compatible Windows API forwarding, then rerun `CartMigrationTest` and the focused F-004 PostgreSQL selector. A machine restart may recreate the missing API socket, but it affects the shared host and must not be attempted without the user's explicit approval. Do not remove any socket or change Podman/Testcontainers configuration unless a specific cause is verified.

Keep the runtime guard in place. Do not switch to H2, disable Ryuk, expose an unauthenticated TCP socket, or alter application migrations to work around an unavailable test runtime.

**Alternatives**:
- If forwarding still fails after an approved restart, collect Podman machine diagnostics and verify the exact AF_UNIX endpoint before considering a narrowly scoped repair; do not infer the previously observed bind conflict.

**Files likely to change**:
- No application source or migration changes are indicated by current evidence.
- `.specify/bugs/testcontainers-podman-connection/fix.md` should record the authorized host-level action and its verification.

**Tests to add or update**:
- No code test is needed for the host endpoint repair.
- Rerun `.\mvnw.cmd -B -ntp -o '-Dtest=CartMigrationTest' test` and verify both clean-install and V4-upgrade migration cases execute.

## Risks & Considerations

- Restarting the Podman machine can interrupt workloads on a shared host; no running containers were listed, but approval is still required.
- Do not delete the API socket or expose a TCP endpoint without evidence and explicit approval.
- A successful Podman CLI check does not prove that Testcontainers can reach the Docker-compatible API.
- The database-backed acceptance and regression tests remain unverified until they run against PostgreSQL.

## Open Questions

- [NEEDS CLARIFICATION: May the Podman machine be restarted to restore its missing Windows API-forwarding socket?]
- [NEEDS CLARIFICATION: If a restart does not restore forwarding, may narrowly scoped host-level repair be considered after collecting further diagnostics?]
