## What are you submitting?
- [ ] **Card** (`cards/<slug>.json`)
- [ ] **Extension listing** (`extensions/<slug>.json`)

## Checklist
- [ ] File is named `<slug>.json` and matches the `"slug"` field inside
- [ ] Passed `node scripts/validate.mjs` locally (or CI check is green)
- [ ] No `.apk` or binary files committed to git
- [ ] If submitting an Extension: `permissions` accurately lists every `<uses-permission>` in `AndroidManifest.xml`, and `sourceUrl` / `downloadUrl` point to your public HTTPS repository & release

## Notes / Preview
<!-- Optional: describe your card or extension -->
