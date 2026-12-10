import { randomUUID } from "node:crypto";
import { execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import type { FullConfig } from "@playwright/test";

const repoRoot = fileURLToPath(new URL("../../", import.meta.url));
const script = fileURLToPath(new URL("./environment.ps1", import.meta.url));

export default function globalSetup(_config: FullConfig): void {
  void _config;
  const runId = randomUUID().replaceAll("-", "");
  process.env.BOOKWORM_E2E_RUN_ID = runId;
  execFileSync(
    "powershell.exe",
    ["-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script, "-Action", "start", "-RunId", runId],
    { cwd: repoRoot, stdio: "inherit" },
  );
}
