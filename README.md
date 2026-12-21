# MyVault

A personal knowledge vault and Markdown workspace with independent **Web** (Next.js 16 + PostgreSQL + installable PWA) and **Android** (native Kotlin + Jetpack Compose + Room) editions sharing the unified **Folded V** visual identity.

> Android and Web operate as independent editions with feature parity and portable JSON backup/import. There is no automatic cloud sync between them.

## Highlights

### Web Edition (`src/`)
- **Next.js 16 + React 19 + Tailwind CSS v4** with Drizzle ORM and **Neon PostgreSQL**.
- **Full-screen installable PWA** (`src/app/manifest.ts`, `public/sw.js` security-first cache that never stores `/api/*`, `src/components/PwaManager.tsx`, safe-area insets, dynamic theme-color sync, **Folded V** maskable/transparent icons).
- **Spaces, Entries & Views:** Unboxed Spaces Home, Cards and List views with expandable rows and logical line counts, pinned entries, and WCAG AAA accessible tag chips (`src/lib/colorContrast.ts`).
- **GitHub-grade Markdown:** GFM rendering with `>=768px` split-pane live preview and strict URL sanitization (`sanitizeSafeUrl`).
- **Inline Private Media & Storage:** Pluggable `@vercel/blob` storage with local disk fallback in development, magic-byte validation, inline image upload + lightbox, and a dedicated **Storage** settings tab for cleanup.
- **Tag Identity Policy:** Reusable and space-scoped tags (`src/lib/tagIdentity.ts`) with lossless v2 JSON export and v1/v2 import compatibility.
- **Single-Owner Vault Lock & Hardening:** Optional `VAULT_PASSCODE` gate with cached async `scrypt` verification, per-IP sliding-window login rate limiting (`429` + `Retry-After`), HMAC-signed `HttpOnly` session cookies, hardened CSRF checks (`Origin`/`Referer` + `Sec-Fetch-Site`), and strict CSP (`'unsafe-eval'` limited to development).

### Android Edition (`android/`)
- **Native Kotlin + Jetpack Compose** (`com.myvault.app`, v1.1.0, `versionCode = 6`, minSdk 24, targetSdk 34) with offline-first **Room** database and **DataStore** preferences.
- **Zero `INTERNET` permission:** All notes, covers, inline images, and settings stay local on-device.
- **Unified Folded V launcher icons:** Adaptive, monochrome, and legacy drawables matching the Web PWA.
- **Feature parity:** GitHub-grade Markdown preview, Cards & List views with expandable rows, inline private media storage with **Settings → Storage** cleanup, Tag Identity Policy (lossless Room v1→v2 migration), and portable JSON backup/import.

See [`android/README.md`](android/README.md) for signing secrets, APK identity verification, and physical-device checklists.

## Local Development

### Web

```bash
npm install
cp .env.example .env.local
npm run dev
```

Apply database migrations (lossless and idempotent):
- `drizzle/0001_media_assets.sql` — adds `media_assets` table for tracked uploads.
- `drizzle/0002_tag_identity_scopes.sql` — adds tag scope columns for the Tag Identity Policy.

#### Environment Variables

| Variable | Required | Description |
| --- | --- | --- |
| `DATABASE_URL` | Yes | Pooled PostgreSQL connection string (e.g., Neon). |
| `DATABASE_URL_UNPOOLED` | Migrations | Direct unpooled PostgreSQL connection string for Drizzle migrations. |
| `BLOB_READ_WRITE_TOKEN` | Prod media | Vercel Blob token. Falls back to local disk storage in development when omitted. |
| `VAULT_PASSCODE` | Optional | Enables the single-owner lock screen and protects all `/api/*` routes. |
| `VAULT_SESSION_SECRET` | Recommended | Session signing key (`>= 32` random chars recommended in production). Falls back to a key derived from `VAULT_PASSCODE` if unset. |
| `APP_ORIGIN` | Optional | Canonical origin override (e.g., `https://vault.example.com`) for strict CSRF validation behind proxies. |

#### Web Checks & Visual Verification

```bash
npm run typecheck
npm run lint
npm test
npm run build
npm run test:visual
```

### Android

Requires JDK 17 and Android SDK 34:

```bash
cd android
./gradlew --no-daemon :app:testDebugUnitTest :app:recordRoborazziDebug :app:assembleDebug
```

## CI/CD & Releases

- **`.github/workflows/ci.yml`** — Runs on pull requests and pushes to `main`: Web typecheck, lint, Vitest unit tests, production build, and Playwright visual snapshots (`myvault-web-ui-screenshots`), plus Android unit tests, Roborazzi JVM UI screenshots (`myvault-ui-screenshots`), and debug APK (`myvault-debug-apk`).
- **`.github/workflows/release-and-snapshots.yml`** — Manual (`workflow_dispatch`) and tag-triggered (`v*`) builds for signed Android release APKs using repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.
