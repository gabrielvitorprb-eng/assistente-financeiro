// Validação local sem deploy, chamadas ao Render ou leitura de credenciais.
import assert from "node:assert/strict";
import {
  cpSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  readdirSync,
  rmSync,
  symlinkSync,
  writeFileSync,
} from "node:fs";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { permissions } from "../frontend/src/services/scopes.js";

const repo = fileURLToPath(new URL("../", import.meta.url));
const frontend = join(repo, "frontend");
const origin = "https://finora-v2-lab-gv86.onrender.com";
const release = join(repo, "target", "finora");
const read = (path) => readFileSync(path, "utf8");
const profile = read(
  join(repo, "src/main/resources/application-production.properties"),
).split(/\r?\n/);
for (const setting of [
  "spring.jpa.hibernate.ddl-auto=none",
  "FINORA_REQUIRE_VERIFIED=false",
  "FINORA_REGISTRATION=false",
]) {
  assert(
    profile.includes(setting),
    "Confira o perfil de produção e a política de acesso.",
  );
}
const contract = JSON.parse(
  read(join(repo, "src/main/resources/static/openapi.json")),
);
assert.equal(contract.info.version, "2.1.0");
assert.equal(contract.openapi, "3.0.3");
assert.deepEqual(contract.servers, [{ url: "/api/integrations/v1" }]);
assert.deepEqual(contract.security, [{ MuseKey: [] }]);
assert.deepEqual(contract.components.securitySchemes.MuseKey, {
  type: "apiKey",
  in: "header",
  name: "X-API-Key",
});
const ops = Object.values(contract.paths).flatMap((path) =>
  Object.values(path),
);
assert.equal(ops.length, 30);
assert.deepEqual(
  ops.map((o) => o.operationId.replace("_", ":")).sort(),
  Object.keys(permissions).sort(),
);
for (const op of ops)
  assert.deepEqual(op.security ?? contract.security, contract.security);
assert(
  contract.paths["/imports"].post.parameters.some(
    (p) =>
      p.in === "header" &&
      p.name === "Idempotency-Key" &&
      p.required &&
      p.schema.format === "uuid",
  ),
);
contract.servers[0].url = origin + contract.servers[0].url;
console.log(
  "OK perfil, 30 operações, escopos, autenticação e idempotência do Muse.",
);

const stage = mkdtempSync(join(tmpdir(), "finora-candidato-"));
try {
  for (const item of [
    "src",
    "public",
    "index.html",
    "vercel.json",
    "vite.config.js",
    "shell.mjs",
    "worker.js",
    "package.json",
  ]) {
    cpSync(join(frontend, item), join(stage, item), { recursive: true });
  }
  symlinkSync(
    join(frontend, "node_modules"),
    join(stage, "node_modules"),
    "dir",
  );
  function build(overrides) {
    return spawnSync("npm", ["run", "build"], {
      cwd: stage,
      encoding: "utf8",
      timeout: 90000,
      env: {
        PATH: process.env.PATH,
        HOME: stage,
        npm_config_offline: "true",
        npm_config_update_notifier: "false",
        VERCEL_ENV: "production",
        VITE_API_URL: origin,
        ...overrides,
      },
    });
  }
  for (const api of [
    "http://localhost:8080",
    "https://outro.invalid",
    origin + "/api",
  ]) {
    assert.match(build({ VITE_API_URL: api }).stderr, /Confira VITE_API_URL/);
  }
  assert.match(
    build({ VITE_FAKE_SECRET: "synthetic" }).stderr,
    /Variável pública não prevista/,
  );
  const result = build({});
  assert.equal(result.status, 0, result.stderr.slice(0, 500));
  const dist = join(stage, "dist");
  const js = readdirSync(join(dist, "assets"))
    .filter((f) => f.endsWith(".js"))
    .map((f) => read(join(dist, "assets", f)))
    .join("\n");
  assert(js.includes(origin));
  assert(!js.includes("Criar nova conta"));
  assert(!js.includes("Esqueci minha senha"));
  assert(js.includes("Recuperação por e-mail temporariamente indisponível."));
  assert(
    !/BREVO_API_KEY|DB_PASSWORD|jdbc:postgresql|https?:\/\/localhost:\d+/.test(
      js,
    ),
  );
  assert(read(join(dist, "sw.js")).includes("sha256-"));
  assert.equal(
    JSON.parse(read(join(dist, "manifest.webmanifest"))).display,
    "standalone",
  );
  mkdirSync(release, { recursive: true });
  writeFileSync(
    join(release, "muse-2.1.0.json"),
    JSON.stringify(contract, null, 2) + "\n",
  );
  assert.deepEqual(
    JSON.parse(read(join(repo, "docs/muse/finora-2.1.0.json"))),
    contract,
    "O arquivo de importação do Muse mudou. Confira a origem, a versão e o contrato gerado em target/finora.",
  );
  console.log(
    "OK build Vercel restrito e quatro configurações inseguras recusadas.",
  );
  console.log(
    "Cópia do contrato para uso após o corte em " +
      resolve(release, "muse-2.1.0.json"),
  );
} finally {
  rmSync(stage, { recursive: true, force: true });
}
