# Vulcan Addons

Community directory and official extensions for **[Vulcan Launcher](https://github.com/krishnanunnir/vulcan-launcher)** ([vulcanlauncher.dev](https://vulcanlauncher.dev)) — live at **[addon.vulcanlauncher.dev](https://addon.vulcanlauncher.dev)**.

- **Main Launcher Repo:** [krishnanunnir/vulcan-launcher](https://github.com/krishnanunnir/vulcan-launcher)
- **Live Gallery:** [addon.vulcanlauncher.dev](https://addon.vulcanlauncher.dev)
- **Card Maker:** [vulcanlauncher.dev/cards](https://vulcanlauncher.dev/cards/)

Vulcan Launcher itself stays 100% offline with zero `INTERNET` permission. This repository hosts:

1. **Cards (`cards/*.json`)** — Pure declarative `vulcan-card-1` JSON cards (≤ 8 KB, zero code execution). Browse with live Android previews on the website and import into Vulcan in one tap via a portable `#c=` link.
2. **Extensions (`extensions/*.json`)** — Directory of Android extension APKs implementing Vulcan Extension Protocol v1. Every listing transparently shows its Android permissions, card screenshot, and links directly to source + releases.
3. **Official Extensions (`official-extensions/`)** — Source code for the 7 first-party Vulcan extensions (`Vulcan Weather`, `Vulcan Desk`, `Vulcan Horizon`, `Vulcan Pulse`, `Vulcan Tasks`, `Vulcan Currency`, `Vulcan Quotes`), published via [GitHub Releases](https://github.com/krishnanunnir/vulcan-addons/releases) with SHA-256 checksums.

---

## Submit a Card or Extension

See [CONTRIBUTING.md](CONTRIBUTING.md) for the JSON schemas and checklist.

```bash
# Validate every card & extension locally (Node 20+, zero npm packages)
node scripts/validate.mjs

# Rebuild the gallery catalog locally
node scripts/build-site.mjs
```

---

## Subdomain Setup (`addon.vulcanlauncher.dev`)

1. Push this repo to `github.com/krishnanunnir/vulcan-addons`.
2. In Cloudflare DNS for `vulcanlauncher.dev`, add one CNAME record:
   - **Type:** `CNAME`
   - **Name:** `addon`
   - **Target:** `krishnanunnir.github.io`
   - **Proxy status:** DNS only (grey cloud) while GitHub issues TLS, or Proxied after HTTPS is active
3. In GitHub repo **Settings → Pages**:
   - **Source:** `GitHub Actions`
   - **Custom domain:** `addon.vulcanlauncher.dev` (enable **Enforce HTTPS**)

Merging any PR to `main` automatically validates all JSONs, regenerates `docs/catalog.json`, and deploys `addon.vulcanlauncher.dev`.
