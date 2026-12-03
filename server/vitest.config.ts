import { cloudflareTest, readD1Migrations } from "@cloudflare/vitest-plugin";
import { defineConfig } from "vitest/config";

export default defineConfig(async () => {
  const migrations = await readD1Migrations("./migrations");
  return {
    plugins: [
      cloudflareTest({
        wrangler: { configPath: "./wrangler.jsonc" },
        // GOOGLE_CLIENT_ID is empty in wrangler.jsonc: the tests sign their Google ID tokens for this one.
        miniflare: { bindings: { TEST_MIGRATIONS: migrations, GOOGLE_CLIENT_ID: "test-web-client.apps.googleusercontent.com" } },
      }),
    ],
    test: { setupFiles: ["./test/apply-migrations.ts"] },
  };
});
