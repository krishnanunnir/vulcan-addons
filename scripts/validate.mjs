#!/usr/bin/env node
/**
 * Strict zero-dependency validator for vulcan-addons.
 * Mirrors dev.vulcanlauncher.model.Cards.kt & Extensions.kt rules.
 */
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");

const CARD_MAX_DSL_BYTES = 8 * 1024;
const CARD_MAX_PARAMS = 8;
const EXT_MAX_BLOCKS = 6;
const EXT_MAX_ROWS = 6;
const EXT_MAX_COLUMNS = 4;
const EXT_MAX_CHIPS = 3;
const SVG_MAX_CHARS = 512;
const SVG_MAX_OPS = 64;

const EXT_SYMBOLS = new Set([
  "sun", "cloud", "partly_cloudy", "rain", "storm", "snow", "moon", "wind", "droplet", "flame",
  "clock", "search", "star", "bolt", "globe", "link", "info", "folder", "apps", "notifications",
  "home", "person", "sparkle", "settings", "download", "check", "lock", "refresh", "edit",
  "play", "pause", "prev", "next"
]);

const BLOCK_TYPES = new Set(["hero", "ring", "clock", "columns", "sparkline", "dots", "rows", "chips"]);
const PARAM_TYPES = new Set(["text", "int", "toggle", "choice", "tz", "date"]);
const REFRESH_MODES = new Set(["static", "minute", "battery", "screen"]);
const CAPABILITIES = new Set(["glance", "card", "search"]);

const SLUG_RE = /^[a-z][a-z0-9-]{1,40}$/;
const CARD_ID_RE = /^[a-z][a-z0-9_-]{0,31}$/;
const PARAM_KEY_RE = /^[a-zA-Z][a-zA-Z0-9_-]{0,31}$/;
const SIZE_RE = /^[2-6]x[1-6]$/;
const HEX_RE = /^#[0-9a-fA-F]{6}$/;
const TAG_RE = /^[a-z0-9][a-z0-9-]{0,23}$/;
const PKG_RE = /^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*){2,}$/;
const PERM_RE = /^[A-Z][A-Z0-9_]{1,63}$/;
const SHA256_RE = /^[0-9a-fA-F]{64}$/;
const SVG_CHARS_RE = /^[MmLlHhVvCcSsQqTtAaZz0-9.,+\-\s]+$/;

function utf8Bytes(str) {
  return Buffer.byteLength(str, "utf8");
}

function isHttpsUrl(raw) {
  if (typeof raw !== "string") return false;
  try {
    const u = new URL(raw);
    return u.protocol === "https:" && Boolean(u.hostname);
  } catch {
    return false;
  }
}

function validateSvgPath(body) {
  if (!body || body.length > SVG_MAX_CHARS) return `SVG path must be 1..${SVG_MAX_CHARS} chars`;
  if (!SVG_CHARS_RE.test(body)) return "SVG path contains disallowed characters";
  const cmds = body.match(/[MmLlHhVvCcSsQqTtAaZz]/g) || [];
  if (cmds.length === 0) return "SVG path has no draw commands";
  if (cmds.length > SVG_MAX_OPS) return `SVG path has ${cmds.length} commands (max ${SVG_MAX_OPS})`;
  const nums = body.match(/[+-]?(?:\d+\.?\d*|\.\d+)/g) || [];
  for (const n of nums) {
    const v = Number(n);
    if (!Number.isFinite(v) || Math.abs(v) > 1000) return `SVG path number out of bounds: ${n}`;
  }
  return null;
}

function validateSymbol(raw) {
  if (raw == null || raw === "") return null;
  if (typeof raw !== "string") return "symbol must be a string";
  const s = raw.trim();
  if (s.includes("{") && s.includes("}")) return null; // token-resolved symbol
  if (EXT_SYMBOLS.has(s)) return null;
  if (s.startsWith("svg:") || s.startsWith("svgf:")) {
    return validateSvgPath(s.slice(s.indexOf(":") + 1).trim());
  }
  return `unknown symbol "${s}" (use one of the 33 built-ins or svg:/svgf: path)`;
}

function validateAction(raw) {
  if (raw == null || raw === "") return null;
  if (typeof raw !== "string") return "action must be a string";
  const s = raw.trim();
  if (s.length > 256) return "action exceeds 256 chars";
  if (s.startsWith("counter:") || s.startsWith("copy:") || s.startsWith("vulcan:")) return null;
  if (s.startsWith("timer:")) {
    const parts = s.slice(6).split(":");
    if (CARD_ID_RE.test(parts[0] || "") && (parts[1] === "toggle" || parts[1] === "reset")) return null;
    return `invalid timer action "${s}"`;
  }
  if (s === "media:toggle" || s === "media:next" || s === "media:prev") return null;
  return `disallowed action "${s}"`;
}

function validateCardDsl(card, errors, prefix) {
  if (!card || typeof card !== "object" || Array.isArray(card)) {
    errors.push(`${prefix}: "card" must be an object`);
    return;
  }
  const bytes = utf8Bytes(JSON.stringify(card));
  if (bytes > CARD_MAX_DSL_BYTES) {
    errors.push(`${prefix}: card payload is ${bytes} B (max ${CARD_MAX_DSL_BYTES} B)`);
  }
  if (card.v !== 1) errors.push(`${prefix}: card.v must be 1`);
  if (typeof card.id !== "string" || !CARD_ID_RE.test(card.id)) {
    errors.push(`${prefix}: card.id must match ${CARD_ID_RE}`);
  }
  if (card.size !== undefined && (typeof card.size !== "string" || !SIZE_RE.test(card.size))) {
    errors.push(`${prefix}: card.size must match WxH (2..6 x 1..6)`);
  }
  if (card.refresh !== undefined && !REFRESH_MODES.has(card.refresh)) {
    errors.push(`${prefix}: card.refresh must be one of ${[...REFRESH_MODES].join(", ")}`);
  }
  if (card.tap !== undefined) {
    const err = validateAction(card.tap);
    if (err) errors.push(`${prefix}: card.tap — ${err}`);
  }
  if (card.colors !== undefined) {
    if (!card.colors || typeof card.colors !== "object" || Array.isArray(card.colors)) {
      errors.push(`${prefix}: card.colors must be an object`);
    } else {
      for (const [k, v] of Object.entries(card.colors)) {
        if (!["bg", "text", "accent"].includes(k)) {
          errors.push(`${prefix}: card.colors.${k} is not supported (only bg, text, accent)`);
        } else if (typeof v !== "string" || (!HEX_RE.test(v.trim()) && !v.includes("{param."))) {
          errors.push(`${prefix}: card.colors.${k} must be #RRGGBB or a {param.*} token`);
        }
      }
    }
  }
  if (card.params !== undefined) {
    if (!card.params || typeof card.params !== "object" || Array.isArray(card.params)) {
      errors.push(`${prefix}: card.params must be an object`);
    } else {
      const entries = Object.entries(card.params);
      if (entries.length > CARD_MAX_PARAMS) {
        errors.push(`${prefix}: card.params has ${entries.length} items (max ${CARD_MAX_PARAMS})`);
      }
      for (const [k, def] of entries) {
        if (!PARAM_KEY_RE.test(k)) errors.push(`${prefix}: param key "${k}" is invalid`);
        if (!def || typeof def !== "object" || !PARAM_TYPES.has(def.type)) {
          errors.push(`${prefix}: param "${k}" has invalid type`);
        }
      }
    }
  }
  if (!Array.isArray(card.blocks) || card.blocks.length === 0) {
    errors.push(`${prefix}: card.blocks must have at least 1 block`);
    return;
  }
  if (card.blocks.length > EXT_MAX_BLOCKS) {
    errors.push(`${prefix}: card.blocks has ${card.blocks.length} items (max ${EXT_MAX_BLOCKS})`);
  }
  card.blocks.forEach((b, i) => {
    const bp = `${prefix}.blocks[${i}]`;
    if (!b || typeof b !== "object" || Array.isArray(b)) {
      errors.push(`${bp}: must be an object`);
      return;
    }
    if (!BLOCK_TYPES.has(b.type)) {
      errors.push(`${bp}: unsupported block type "${b.type}"`);
      return;
    }
    if (b.symbol !== undefined) {
      const err = validateSymbol(b.symbol);
      if (err) errors.push(`${bp}.symbol: ${err}`);
    }
    if (b.type === "columns") {
      if (!Array.isArray(b.items) || b.items.length < 2 || b.items.length > EXT_MAX_COLUMNS) {
        errors.push(`${bp}: columns.items must have 2..${EXT_MAX_COLUMNS} items`);
      } else {
        b.items.forEach((c, j) => {
          const err = validateSymbol(c?.symbol);
          if (err) errors.push(`${bp}.items[${j}].symbol: ${err}`);
        });
      }
    } else if (b.type === "rows") {
      if (!Array.isArray(b.items) || b.items.length < 1 || b.items.length > EXT_MAX_ROWS) {
        errors.push(`${bp}: rows.items must have 1..${EXT_MAX_ROWS} items`);
      } else {
        b.items.forEach((r, j) => {
          const sErr = validateSymbol(r?.symbol);
          if (sErr) errors.push(`${bp}.items[${j}].symbol: ${sErr}`);
          const aErr = validateAction(r?.actionId);
          if (aErr) errors.push(`${bp}.items[${j}].actionId: ${aErr}`);
        });
      }
    } else if (b.type === "chips") {
      if (!Array.isArray(b.items) || b.items.length < 1 || b.items.length > EXT_MAX_CHIPS) {
        errors.push(`${bp}: chips.items must have 1..${EXT_MAX_CHIPS} items`);
      } else {
        b.items.forEach((c, j) => {
          const sErr = validateSymbol(c?.symbol);
          if (sErr) errors.push(`${bp}.items[${j}].symbol: ${sErr}`);
          const aErr = validateAction(c?.actionId);
          if (aErr) errors.push(`${bp}.items[${j}].actionId: ${aErr}`);
        });
      }
    }
  });
}

function validateCardListing(filePath, errors) {
  const rel = path.relative(ROOT, filePath);
  const expectedSlug = path.basename(filePath, ".json");
  let data;
  try {
    data = JSON.parse(fs.readFileSync(filePath, "utf8"));
  } catch (e) {
    errors.push(`${rel}: invalid JSON (${e.message})`);
    return null;
  }
  if (!data || typeof data !== "object" || Array.isArray(data)) {
    errors.push(`${rel}: root must be an object`);
    return null;
  }
  if (data.slug !== expectedSlug || !SLUG_RE.test(data.slug)) {
    errors.push(`${rel}: "slug" must match filename "${expectedSlug}" and ${SLUG_RE}`);
  }
  if (typeof data.name !== "string" || data.name.trim().length < 1 || data.name.length > 40) {
    errors.push(`${rel}: "name" must be 1..40 chars`);
  }
  if (typeof data.description !== "string" || data.description.trim().length < 4 || data.description.length > 180) {
    errors.push(`${rel}: "description" must be 4..180 chars`);
  }
  if (typeof data.author !== "string" || data.author.trim().length < 1 || data.author.length > 40) {
    errors.push(`${rel}: "author" must be 1..40 chars`);
  }
  if (data.authorUrl !== undefined && !isHttpsUrl(data.authorUrl)) {
    errors.push(`${rel}: "authorUrl" must be a valid https:// URL`);
  }
  if (!Array.isArray(data.tags) || data.tags.length < 1 || data.tags.length > 6 || !data.tags.every(t => typeof t === "string" && TAG_RE.test(t))) {
    errors.push(`${rel}: "tags" must be 1..6 lowercase tags`);
  }
  validateCardDsl(data.card, errors, rel);
  return data;
}

function validateExtensionListing(filePath, errors) {
  const rel = path.relative(ROOT, filePath);
  const expectedSlug = path.basename(filePath, ".json");
  let data;
  try {
    data = JSON.parse(fs.readFileSync(filePath, "utf8"));
  } catch (e) {
    errors.push(`${rel}: invalid JSON (${e.message})`);
    return null;
  }
  if (!data || typeof data !== "object" || Array.isArray(data)) {
    errors.push(`${rel}: root must be an object`);
    return null;
  }
  if (data.slug !== expectedSlug || !SLUG_RE.test(data.slug)) {
    errors.push(`${rel}: "slug" must match filename "${expectedSlug}" and ${SLUG_RE}`);
  }
  if (typeof data.name !== "string" || data.name.trim().length < 1 || data.name.length > 50) {
    errors.push(`${rel}: "name" must be 1..50 chars`);
  }
  if (typeof data.packageId !== "string" || !PKG_RE.test(data.packageId)) {
    errors.push(`${rel}: "packageId" must be a valid Android applicationId`);
  }
  if (typeof data.version !== "string" || data.version.trim().length < 1 || data.version.length > 32) {
    errors.push(`${rel}: "version" must be 1..32 chars`);
  }
  if (typeof data.description !== "string" || data.description.trim().length < 4 || data.description.length > 220) {
    errors.push(`${rel}: "description" must be 4..220 chars`);
  }
  if (typeof data.author !== "string" || data.author.trim().length < 1 || data.author.length > 40) {
    errors.push(`${rel}: "author" must be 1..40 chars`);
  }
  if (data.authorUrl !== undefined && !isHttpsUrl(data.authorUrl)) {
    errors.push(`${rel}: "authorUrl" must be a valid https:// URL`);
  }
  if (data.protocol !== 1) {
    errors.push(`${rel}: "protocol" must be 1`);
  }
  if (!Array.isArray(data.capabilities) || !data.capabilities.length || !data.capabilities.every(c => CAPABILITIES.has(c))) {
    errors.push(`${rel}: "capabilities" must be a non-empty subset of glance, card, search`);
  }
  if (!Array.isArray(data.permissions) || !data.permissions.every(p => typeof p === "string" && PERM_RE.test(p))) {
    errors.push(`${rel}: "permissions" must be an array of Android permission names (e.g. "INTERNET") or []`);
  }
  if (data.cards !== undefined) {
    if (!Array.isArray(data.cards)) {
      errors.push(`${rel}: "cards" must be an array`);
    } else {
      data.cards.forEach((c, i) => {
        if (!c || typeof c.id !== "string" || typeof c.label !== "string" || !SIZE_RE.test(c.size || "")) {
          errors.push(`${rel}: cards[${i}] must have id, label, and valid size`);
        }
      });
    }
  }
  if (!Array.isArray(data.tags) || data.tags.length < 1 || data.tags.length > 6 || !data.tags.every(t => typeof t === "string" && TAG_RE.test(t))) {
    errors.push(`${rel}: "tags" must be 1..6 lowercase tags`);
  }
  if (!isHttpsUrl(data.sourceUrl)) {
    errors.push(`${rel}: "sourceUrl" must be a valid https:// URL`);
  }
  if (!isHttpsUrl(data.downloadUrl)) {
    errors.push(`${rel}: "downloadUrl" must be a valid https:// URL`);
  }
  if (data.sha256 !== undefined && (typeof data.sha256 !== "string" || !SHA256_RE.test(data.sha256))) {
    errors.push(`${rel}: "sha256" must be a 64-character hex string`);
  }
  if (data.screenshot !== undefined) {
    if (typeof data.screenshot !== "string" || !/^screenshots\/[a-z0-9-]+\.(png|webp|jpg)$/.test(data.screenshot)) {
      errors.push(`${rel}: "screenshot" must match screenshots/<slug>.(png|webp|jpg)`);
    } else if (!fs.existsSync(path.join(ROOT, "docs", data.screenshot))) {
      errors.push(`${rel}: screenshot file docs/${data.screenshot} does not exist`);
    }
  }
  return data;
}

function checkNoStrayBinaries(dir, errors) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name === ".git" || entry.name === "node_modules" || entry.name === "build" || entry.name === ".gradle") continue;
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      checkNoStrayBinaries(full, errors);
    } else if (/\.(apk|aab|keystore|jks)$/i.test(entry.name)) {
      errors.push(`${path.relative(ROOT, full)}: binary APK/keystore files must not be committed to git (use GitHub Releases)`);
    }
  }
}

export function validateRepo() {
  const errors = [];
  checkNoStrayBinaries(ROOT, errors);

  const cardsDir = path.join(ROOT, "cards");
  const extsDir = path.join(ROOT, "extensions");
  const cardFiles = fs.existsSync(cardsDir)
    ? fs.readdirSync(cardsDir).filter(f => f.endsWith(".json")).sort().map(f => path.join(cardsDir, f))
    : [];
  const extFiles = fs.existsSync(extsDir)
    ? fs.readdirSync(extsDir).filter(f => f.endsWith(".json")).sort().map(f => path.join(extsDir, f))
    : [];

  const cards = [];
  const exts = [];
  const pkgIds = new Set();

  for (const f of cardFiles) {
    const c = validateCardListing(f, errors);
    if (c) cards.push(c);
  }
  for (const f of extFiles) {
    const e = validateExtensionListing(f, errors);
    if (e) {
      if (pkgIds.has(e.packageId)) errors.push(`${path.relative(ROOT, f)}: duplicate packageId "${e.packageId}"`);
      pkgIds.add(e.packageId);
      exts.push(e);
    }
  }

  return { ok: errors.length === 0, errors, cards, extensions: exts };
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const res = validateRepo();
  if (!res.ok) {
    console.error("Validation failed:");
    for (const err of res.errors) console.error("  - " + err);
    process.exit(1);
  }
  console.log(`Validated ${res.cards.length} cards and ${res.extensions.length} extensions — all OK.`);
}
