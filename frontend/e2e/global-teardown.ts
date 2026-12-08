import { execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import type { FullConfig } from "@playwright/test";

const repoRoot = fileURLToPath(new URL("../../", import.meta.url));
const script = fileURLToPath(new URL("./environment.ps1", import.meta.url));

export default function globalTeardown(_config: FullConfig): void {
  void _config;
  execFileSync(
    "powershell.exe",
    ["-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script, "-Action", "stop"],
    {
      cwd: repoRoot,
      stdio: "inherit",
    },
  );
}
