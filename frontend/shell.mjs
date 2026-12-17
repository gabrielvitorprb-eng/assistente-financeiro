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
const integrity = {};
for (const f of shell) {
  const file = readFileSync("dist" + (f === "/" ? "/index.html" : f));
  integrity[f] = "sha256-" + createHash("sha256").update(file).digest("base64");
}
hash.update(JSON.stringify(integrity));
writeFileSync(
  "dist/sw.js",
  'const version="finora-' +
    hash.digest("hex").slice(0, 18) +
    '",shell=' +
    JSON.stringify(shell) +
    ",integrity=" +
    JSON.stringify(integrity) +
    ";\n" +
    readFileSync("worker.js", "utf8"),
);
