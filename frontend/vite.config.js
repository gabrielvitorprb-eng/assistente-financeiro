import { defineConfig, loadEnv } from "vite";
import { readFileSync } from "node:fs";

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), "");
  const apiTarget = env.VITE_API_URL || "http://localhost:8080";

  const restricted = env.VERCEL_ENV === "production";
  if (restricted) {
    const headers = JSON.parse(
      readFileSync(new URL("./vercel.json", import.meta.url)),
    ).headers;
    const csp = headers
      .flatMap((rule) => rule.headers)
      .find((h) => h.key === "Content-Security-Policy");
    const connect = csp?.value
      .split(";")
      .map((part) => part.trim())
      .find((part) => part.startsWith("connect-src "));
    if (
      !apiTarget.startsWith("https://") ||
      new URL(apiTarget).origin !== apiTarget ||
      connect !== "connect-src 'self' " + apiTarget
    ) {
      throw Error(
        "Confira VITE_API_URL e a origem HTTPS de connect-src em vercel.json.",
      );
    }
    for (const name of Object.keys(env).filter(
      (k) => k.startsWith("VITE_") && !k.startsWith("VITE_VERCEL_"),
    )) {
      if (
        ![
          "VITE_API_URL",
          "VITE_REGISTRATION",
          "VITE_MAIL_ENABLED",
          "VITE_PRIVACY_CONTACT",
        ].includes(name)
      )
        throw Error(
          "Variável pública não prevista. Revise a configuração VITE.",
        );
    }
  }

  return {
    define: restricted
      ? {
          "import.meta.env.VITE_MAIL_ENABLED": JSON.stringify(
            env.VITE_MAIL_ENABLED || "false",
          ),
          "import.meta.env.VITE_REGISTRATION": JSON.stringify(
            env.VITE_REGISTRATION || "false",
          ),
        }
      : {},
    server: {
      proxy: {
        "/api": {
          target: apiTarget,
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/api/, ""),
        },
      },
    },
  };
});
