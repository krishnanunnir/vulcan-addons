# Contributing to Vulcan Addons

Card submissions are PR-based and automatically checked by `scripts/validate.mjs`. You never need to edit `docs/catalog.json` — GitHub Actions rebuilds it on merge.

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

**Rules:**
- `card` must be valid `vulcan-card-1` JSON, ≤ 8,192 bytes compact.
- Only built-in symbols or bounded 24×24 `svg:` / `svgf:` paths (≤ 512 chars, ≤ 64 commands).
- Actions must use Vulcan's allowlist (`counter:*`, `timer:*`, `media:*`, `copy:*`, `vulcan:*`).
- Do not set `"official": true` (reserved for first-party cards).
- Run `node scripts/validate.mjs` before opening your PR.
