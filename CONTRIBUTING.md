# Contributing to Vulcan Addons

Submissions are PR-based and automatically checked by `scripts/validate.mjs`. You never need to edit `docs/catalog.json` — GitHub Actions rebuilds it on merge.

---

## Submitting a Card

1. Design and test your card in the [Vulcan Card Maker](https://vulcanlauncher.dev/cards/).
2. Create `cards/<your-slug>.json` (lowercase letters, digits, hyphens):

```json
{
  "slug": "my-card",
  "name": "My Card",
  "description": "One-line summary of what this card shows.",
  "author": "your-github-handle",
  "authorUrl": "https://github.com/your-github-handle",
  "tags": ["minimal", "time"],
  "card": {
    "v": 1,
    "id": "my-card",
    "name": "My Card",
    "size": "4x2",
    "refresh": "minute",
    "blocks": [
      {
        "type": "hero",
        "label": "TODAY",
        "value": "{time.24h}",
        "detail": "{date.weekday_short} {date.day} {date.month_short}",
        "tone": "accent"
      }
    ]
  }
}
```

**Card rules:**
- `card` must be valid `vulcan-card-1` JSON, ≤ 8,192 bytes compact.
- Only built-in symbols or bounded 24×24 `svg:` / `svgf:` paths (≤ 512 chars, ≤ 64 commands).
- Actions must use Vulcan's allowlist (`counter:*`, `timer:*`, `media:*`, `copy:*`, `vulcan:*`).
- Do not set `"official": true` (reserved for first-party cards).

---

## Submitting an Extension APK Listing

Do **not** commit `.apk` binaries to git. Host your releases on GitHub Releases, F-Droid, IzzyOnDroid, Codeberg, or Play Store, and submit a listing at `extensions/<your-slug>.json`:

```json
{
  "slug": "my-extension",
  "name": "My Extension",
  "packageId": "com.example.vulcan.myext",
  "version": "1.0.0",
  "description": "Short summary of what cards/glance/search results it provides.",
  "author": "your-github-handle",
  "authorUrl": "https://github.com/your-github-handle",
  "protocol": 1,
  "capabilities": ["card", "glance"],
  "searchPrefix": "x",
  "cards": [
    { "id": "main", "label": "Main Card", "size": "5x2" }
  ],
  "permissions": [],
  "tags": ["offline", "utility"],
  "screenshot": "screenshots/my-extension.png",
  "sourceUrl": "https://github.com/you/my-vulcan-extension",
  "downloadUrl": "https://github.com/you/my-vulcan-extension/releases/latest",
  "sha256": "optional-64-char-hex-sha256-of-apk"
}
```

**Extension rules:**
- `permissions` must honestly match every `<uses-permission>` in your `AndroidManifest.xml` (use `[]` if zero-permission offline).
- Optional `"screenshot": "screenshots/<slug>.png"` must be an extension-card-only screenshot committed under `docs/screenshots/<slug>.png`.
- `sourceUrl` and `downloadUrl` must be `https://` URLs.
- Run `node scripts/validate.mjs` before opening your PR.
