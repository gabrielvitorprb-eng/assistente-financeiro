import { readFileSync, writeFileSync, readdirSync } from "node:fs";
import { createHash } from "node:crypto";
const shell = [
  "/",
  "/manifest.webmanifest",
  "/finora.svg",
  "/icon-180.png",
  "/icon-192.png",
  "/icon-512.png",
  ...readdirSync("dist/assets")
    .filter((f) => /\.(js|css|woff2)$/.test(f))
    .map((f) => "/assets/" + f),
];
const hash = createHash("sha256");
hash.update(readFileSync("worker.js"));
for (const f of shell)
  hash.update(readFileSync("dist" + (f === "/" ? "/index.html" : f)));
writeFileSync(
  "dist/sw.js",
  'const version="finora-' +
    hash.digest("hex").slice(0, 18) +
    '",shell=' +
    JSON.stringify(shell) +
    ";\n" +
    readFileSync("worker.js", "utf8"),
);
