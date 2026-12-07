# Vulcan Addons

Community cards directory for **[Vulcan Launcher](https://github.com/krishnanunnir/vulcan-launcher)** ([vulcanlauncher.dev](https://vulcanlauncher.dev)) — live at **[addon.vulcanlauncher.dev](https://addon.vulcanlauncher.dev)**.

- **Main Launcher Repo:** [krishnanunnir/vulcan-launcher](https://github.com/krishnanunnir/vulcan-launcher)
- **Live Gallery:** [addon.vulcanlauncher.dev](https://addon.vulcanlauncher.dev)
- **Card Maker:** [vulcanlauncher.dev/cards](https://vulcanlauncher.dev/cards/)

Vulcan Launcher stays 100% offline with zero `INTERNET` permission. Every card in `cards/*.json` is pure declarative `vulcan-card-1` JSON (≤ 8 KB, zero code execution) — browse with live Android previews on the website and import into Vulcan in one tap via a portable `#c=` link.

---

## Submit a Card

See [CONTRIBUTING.md](CONTRIBUTING.md) for the JSON schema and checklist.

```bash
# Validate every card locally (Node 20+, zero npm packages)
node scripts/validate.mjs

# Rebuild the gallery catalog locally
node scripts/build-site.mjs
```

Merging any PR to `main` automatically validates all JSONs, regenerates `docs/catalog.json`, and deploys `addon.vulcanlauncher.dev`.
