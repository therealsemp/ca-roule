// Reads and writes caroule.properties, the configuration of this instance of Ça roule (tools/setup.ts): one
// `key=value` per line, `#` comments. Not committed: each instance has its own.
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

export const ROOT = join(dirname(fileURLToPath(import.meta.url)), "..");
export const PROPERTIES_FILE = join(ROOT, "caroule.properties");

export interface CarouleProperties {
  /** Client ID of the "Web" OAuth client of the Google Cloud project. */
  googleWebClientId: string;
  /** Cloudflare account the server is deployed to. */
  cloudflareAccountId: string;
  /** Address of the deployed server, built into the release app; found by the deployment. */
  serverUrl: string;
  /** Keystore (PKCS12) of the key that signs the release app, base64-encoded. */
  androidKeystoreBase64: string;
  /** Password of that keystore and of its key. */
  androidKeystorePassword: string;
}

const KEYS: Record<keyof CarouleProperties, string> = {
  googleWebClientId: "google.webClientId",
  cloudflareAccountId: "cloudflare.accountId",
  serverUrl: "server.url",
  androidKeystoreBase64: "android.keystoreBase64",
  androidKeystorePassword: "android.keystorePassword",
};

/** The properties; empty values for those not set yet. */
export function readProperties(): CarouleProperties {
  const values = new Map<string, string>();
  if (existsSync(PROPERTIES_FILE)) {
    for (const line of readFileSync(PROPERTIES_FILE, "utf8").split("\n")) {
      const match = /^\s*([^#=\s][^=]*?)\s*=\s*(.*?)\s*$/.exec(line);
      if (match) values.set(match[1]!, match[2]!);
    }
  }
  return {
    googleWebClientId: values.get(KEYS.googleWebClientId) ?? "",
    cloudflareAccountId: values.get(KEYS.cloudflareAccountId) ?? "",
    serverUrl: values.get(KEYS.serverUrl) ?? "",
    androidKeystoreBase64: values.get(KEYS.androidKeystoreBase64) ?? "",
    androidKeystorePassword: values.get(KEYS.androidKeystorePassword) ?? "",
  };
}

/** Sets the given values, keeping the others. */
export function updateProperties(changes: Partial<CarouleProperties>): CarouleProperties {
  const properties = { ...readProperties(), ...changes };
  writeFileSync(
    PROPERTIES_FILE,
    `# Configuration of this instance of Ça roule, written by \`node tools/setup.ts\`. Not committed: back it up.

# Client ID of the "Web" OAuth client of the Google Cloud project (docs/setup/google-cloud.md).
${KEYS.googleWebClientId}=${properties.googleWebClientId}

# Cloudflare account the server is deployed to.
${KEYS.cloudflareAccountId}=${properties.cloudflareAccountId}

# Address of the deployed server, built into the release app. Found by the deployment.
${KEYS.serverUrl}=${properties.serverUrl}

# Key that signs the release app (the APK of the download page): its keystore, base64-encoded, and its password.
# Back up this file: an app signed with another key cannot update the installed one.
${KEYS.androidKeystoreBase64}=${properties.androidKeystoreBase64}
${KEYS.androidKeystorePassword}=${properties.androidKeystorePassword}
`,
  );
  return properties;
}
