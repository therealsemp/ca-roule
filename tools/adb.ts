// adb, to drive the Android emulator from the scripts of tools/. The emulator runs on Windows (tools/emulator.sh):
// from WSL, the adb of the Windows Android SDK; otherwise ADB, or `adb` from the PATH.
import { execFileSync } from "node:child_process";
import { existsSync, readdirSync } from "node:fs";

function findAdb(): string {
  if (process.env.ADB) return process.env.ADB;
  const users = "/mnt/c/Users";
  for (const user of existsSync(users) ? readdirSync(users) : []) {
    const adb = `${users}/${user}/AppData/Local/Android/Sdk/platform-tools/adb.exe`;
    if (existsSync(adb)) return adb;
  }
  return "adb";
}

export const ADB = findAdb();

/** Runs adb with [args]; a file given to it goes through [adbPath]. */
export function adb(...args: string[]): void {
  execFileSync(ADB, args, { stdio: "inherit" });
}

/** [path] as the adb in use reads it: a Windows path for the Windows adb. */
export function adbPath(path: string): string {
  return ADB.endsWith(".exe") ? execFileSync("wslpath", ["-w", path], { encoding: "utf8" }).trim() : path;
}
