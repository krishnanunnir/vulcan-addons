#!/usr/bin/env node
/**
 * Builds docs/catalog.json from validated cards/*.json and extensions/*.json.
 */
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { validateRepo } from "./validate.mjs";

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const OUT = path.join(ROOT, "docs", "catalog.json");
const dryRun = process.argv.includes("--dry-run");

function encodeCardHash(cardObj) {
  const compact = JSON.stringify(cardObj);
  return Buffer.from(compact, "utf8")
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
}

function byOfficialThenName(a, b) {
  const ao = a.official ? 0 : 1;
  const bo = b.official ? 0 : 1;
  if (ao !== bo) return ao - bo;
  return a.name.localeCompare(b.name);
}

const res = validateRepo();
if (!res.ok) {
  console.error("Build aborted — validation errors:");
  for (const err of res.errors) console.error("  - " + err);
  process.exit(1);
}

const catalog = {
  version: 1,
  counts: {
    cards: res.cards.length,
    extensions: res.extensions.length
  },
  cards: res.cards.sort(byOfficialThenName).map(c => {
    const compact = JSON.stringify(c.card);
    const hash = encodeCardHash(c.card);
    return {
      slug: c.slug,
      name: c.name,
      description: c.description,
      author: c.author,
      authorUrl: c.authorUrl || null,
      official: Boolean(c.official),
      tags: c.tags,
      size: c.card.size || "5x2",
      bytes: Buffer.byteLength(compact, "utf8"),
      shareLink: `https://vulcanlauncher.dev/design/#c=${hash}`,
      editorLink: `https://vulcanlauncher.dev/cards/#c=${hash}`,
      card: c.card
    };
  }),
  extensions: res.extensions.sort(byOfficialThenName).map(e => ({
    slug: e.slug,
    name: e.name,
    packageId: e.packageId,
    version: e.version,
    description: e.description,
    author: e.author,
    authorUrl: e.authorUrl || null,
    official: Boolean(e.official),
    protocol: e.protocol,
    capabilities: e.capabilities,
    searchPrefix: e.searchPrefix || null,
    cards: e.cards || [],
    permissions: e.permissions || [],
    tags: e.tags,
    screenshot: e.screenshot || null,
    sourceUrl: e.sourceUrl,
    downloadUrl: e.downloadUrl,
    sha256: e.sha256 || null
  }))
};

const json = JSON.stringify(catalog, null, 2) + "\n";

if (dryRun) {
  console.log(`Dry run OK: ${catalog.counts.cards} cards, ${catalog.counts.extensions} extensions (${Buffer.byteLength(json, "utf8")} B).`);
} else {
  fs.mkdirSync(path.dirname(OUT), { recursive: true });
  fs.writeFileSync(OUT, json, "utf8");
  console.log(`Wrote docs/catalog.json (${catalog.counts.cards} cards, ${catalog.counts.extensions} extensions).`);
}
